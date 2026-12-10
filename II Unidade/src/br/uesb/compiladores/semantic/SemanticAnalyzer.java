package br.uesb.compiladores.semantic;

import br.uesb.compiladores.lexer.Token;
import br.uesb.compiladores.lexer.TokenType;
import br.uesb.compiladores.parser.Diagnostic;
import br.uesb.compiladores.parser.SyntaxNode;
import java.util.*;
import static br.uesb.compiladores.semantic.ValueType.*;
import static br.uesb.compiladores.semantic.Symbol.Kind;

/** Percorre a árvore produzida pelas reduções SLR. Procura um nome no escopo
 * atual antes de consultar o pai; apenas procedimentos abrem um novo escopo. */
public final class SemanticAnalyzer {
    // O tipo descreve o valor; writable e constant distinguem x, (x) e 2 + 3,
    // que podem ter o mesmo tipo, mas não servem igualmente a um parâmetro var.
    private record Param(Token name, ValueType type, boolean byRef) {}
    private record Entry(Symbol symbol, List<Param> params) {}
    private record Expr(ValueType type, boolean writable, boolean constant) {}
    private static final Expr INVALID = new Expr(UNKNOWN,false,false);
    private static final Set<String> IO = Set.of("read","write","writeln");
    private static final class Scope {
        final String name;
        final Scope parent;
        final Map<String,Entry> items = new LinkedHashMap<>();
        Scope(String name, Scope parent) { this.name=name; this.parent=parent; }
        Entry find(String name) {
            // A primeira declaração encontrada é a visível; uma local pode ocultar a externa.
            for (Scope scope = this; scope != null; scope = scope.parent) {
                Entry found = scope.items.get(name);
                if (found != null) return found;
            }
            return null;
        }
    }
    private final Map<String,Symbol> report = new LinkedHashMap<>();
    private final List<Diagnostic> errors = new ArrayList<>();
    public SemanticResult analyze(SyntaxNode program) {
        report.clear();
        errors.clear();
        block(program.child(3),new Scope(program.child(1).token().lexeme(),null));
        return new SemanticResult(Collections.unmodifiableMap(new LinkedHashMap<>(report)),List.copyOf(errors));
    }
    private static String key(Token t) { return t.lexeme().toLowerCase(Locale.ROOT); }
    private static ValueType type(SyntaxNode n) { return ValueType.valueOf(key(n.token()).toUpperCase(Locale.ROOT)); }
    private static boolean number(ValueType t) { return t==INTEGER || t==REAL; }
    private void error(Token t,String msg) {
        errors.add(new Diagnostic(Diagnostic.Phase.SEMANTICO,t.line(),t.column(),msg));
    }
    private void declare(Scope s,Token t,Kind k,ValueType ty,List<Param> params) {
        String id=key(t);
        Symbol v=new Symbol(t.lexeme(),k,ty,t.line());
        Entry prev=s.items.putIfAbsent(id,new Entry(v,List.copyOf(params)));
        if (prev!=null) error(t,"identificador '"+t.lexeme()+"' já declarado na linha "+prev.symbol.line());
        else report.put(s.name+"."+id,v);
    }
    /** As listas de declarações, argumentos e comandos têm cauda recursiva
     * na gramática. Caminhar pela cauda em laço evita uma chamada Java por item. */
    private List<Token> names(SyntaxNode list) {
        List<Token> out=new ArrayList<>(); out.add(list.child(0).token());
        for (SyntaxNode n=list.child(1);!n.empty();n=n.child(2)) out.add(n.child(1).token());
        return out;
    }
    /** BLOCK → SECTIONS PROCS begin STMT_LIST end. A ordem importa:
     * as declarações devem entrar no escopo antes de analisar os comandos. */
    private void block(SyntaxNode block, Scope scope) {
        declareSections(block.child(0), scope);
        for (SyntaxNode procedures = block.child(1); !procedures.empty(); procedures = procedures.child(1)) {
            declareProcedure(procedures.child(0), scope);
        }
        statements(block.child(3), scope);
    }

    private void declareSections(SyntaxNode section, Scope scope) {
        while (!section.empty()) {
            boolean variables = section.child(0).symbol().equals("var");
            SyntaxNode list = section.child(1);
            while (true) {
                SyntaxNode declaration = list.child(0);
                if (variables) {
                    ValueType declaredType = type(declaration.child(2));
                    for (Token name : names(declaration.child(0))) {
                        declare(scope, name, Kind.VARIABLE, declaredType, List.of());
                    }
                } else {
                    Expr initializer = expr(declaration.child(2), scope);
                    if (initializer.type != UNKNOWN && !initializer.constant) {
                        error(declaration.token(), "inicializador de constante exige expressão constante");
                    }
                    declare(scope, declaration.token(), Kind.CONSTANT, initializer.type, List.of());
                }
                if (list.children().size() == 1) break; // última declaração da seção
                list = list.child(1);
            }
            section = section.child(2);
        }
    }

    private void declareProcedure(SyntaxNode procedure, Scope enclosing) {
        Token name = procedure.child(1).token();
        List<Param> signature = params(procedure.child(2));
        // O nome fica no escopo externo antes de visitar o corpo: isso permite recursão.
        declare(enclosing, name, Kind.PROCEDURE, UNKNOWN, signature);
        Scope local = new Scope(enclosing.name + "." + key(name), enclosing);
        for (Param formal : signature) {
            declare(local, formal.name, Kind.PARAMETER, formal.type, List.of());
        }
        block(procedure.child(4), local);
    }
    private List<Param> params(SyntaxNode opt) {
        List<Param> out=new ArrayList<>();
        if (opt.empty()) return out;
        SyntaxNode params=opt.child(1);
        paramGroup(params.child(0),out);
        for (SyntaxNode t=params.child(1);!t.empty();t=t.child(2)) paramGroup(t.child(1),out);
        return out;
    }
    private void paramGroup(SyntaxNode p,List<Param> out) {
        for (Token t:names(p.child(1))) out.add(new Param(t,type(p.child(3)),!p.child(0).empty()));
    }
    private void statements(SyntaxNode list,Scope s) {
        while (true) {
            statement(list.child(0),s);
            if (list.children().size()==2) break;
            list=list.child(2);
        }
    }
    private void statement(SyntaxNode n,Scope s) {
        if (n.symbol().equals("STMT")) n=n.child(0);
        switch(n.child(0).symbol()) {
            case "ID" -> {
                Token id=n.child(0).token();
                if (n.child(1).symbol().equals(":=")) {
                    Expr dst=variable(id,s), src=expr(n.child(2),s);
                    if (dst.type!=UNKNOWN && !dst.writable)
                        error(id,"não é permitido atribuir à constante '"+id.lexeme()+"'");
                    else if (!dst.type.accepts(src.type))
                        error(id,"atribuição incompatível: "+dst.type+" não recebe "+src.type);
                } else call(id,n.child(1),s);
            }
            case "begin" -> statements(n.child(1),s);
            case "if" -> {
                condition(n.child(1),s); statement(n.child(3),s);
                if (n.children().size()==6) statement(n.child(5),s);
            }
            case "while" -> { condition(n.child(1),s); statement(n.child(3),s); }
            case "repeat" -> { statements(n.child(1),s); condition(n.child(3),s); }
            case "for" -> {
                Token id=n.child(1).token(); Expr v=variable(id,s);
                if (v.type!=UNKNOWN && (!v.writable || v.type!=INTEGER))
                    error(id,"o controle do for deve ser uma variável integer");
                for (int i:new int[]{3,5}) {
                    SyntaxNode bound=n.child(i); Expr e=expr(bound,s);
                    if (e.type!=UNKNOWN && e.type!=INTEGER) error(bound.token(),"limite do for deve ser integer");
                }
                statement(n.child(7),s);
            }
            default -> throw new IllegalStateException("Comando sem regra: "+n.symbol());
        }
    }
    private void condition(SyntaxNode n,Scope s) {
        ValueType t=expr(n,s).type;
        if (t!=UNKNOWN && t!=BOOLEAN) error(n.token(),"condição deve ser lógica");
    }
    private Expr variable(Token id,Scope s) {
        Entry e=s.find(key(id));
        if (e==null && !IO.contains(key(id))) { error(id,"identificador '"+id.lexeme()+"' não foi declarado"); return INVALID; }
        if (e==null || e.symbol.kind()==Kind.PROCEDURE) { error(id,"procedimento '"+id.lexeme()+"' não é um valor"); return INVALID; }
        boolean con=e.symbol.kind()==Kind.CONSTANT;
        return new Expr(e.symbol.type(),!con,con);
    }
    private void call(Token id,SyntaxNode opt,Scope s) {
        // Avaliar os argumentos no ambiente de quem chama, não no do procedimento.
        List<SyntaxNode> args=new ArrayList<>();
        if (!opt.empty() && !opt.child(1).empty()) {
            SyntaxNode list=opt.child(1).child(0);
            args.add(list.child(0));
            for (SyntaxNode t=list.child(1);!t.empty();t=t.child(2)) args.add(t.child(1));
        }
        List<Expr> vals=new ArrayList<>();
        for (SyntaxNode a:args) vals.add(expr(a,s));
        String name=key(id); Entry e=s.find(name);
        if (e==null && IO.contains(name)) {
            if (args.isEmpty() && !name.equals("writeln")) error(id,name+" exige ao menos um argumento");
            if (name.equals("read")) for(int i=0;i<vals.size();i++) {
                Expr v=vals.get(i);
                if (v.type!=UNKNOWN && !v.writable) error(args.get(i).token(),"read exige uma variável modificável");
            }
            return;
        }
        if (e==null) { error(id,"procedimento '"+id.lexeme()+"' não foi declarado"); return; }
        if (e.symbol.kind()!=Kind.PROCEDURE) { error(id,"'"+id.lexeme()+"' não é procedimento"); return; }
        if (args.size()!=e.params.size()) error(id,"'"+id.lexeme()+"' espera "+e.params.size()+" argumento(s); recebeu "+args.size());
        for (int i=0;i<Math.min(vals.size(),e.params.size());i++) {
            Param p=e.params.get(i); Expr arg=vals.get(i); Token at=args.get(i).token();
            if (arg.type==UNKNOWN) continue;
            if (p.byRef && !arg.writable) error(at,"parâmetro var '"+p.name.lexeme()+"' exige variável modificável");
            // Por valor, um integer pode ser promovido a real. Por referência,
            // o parâmetro designa o armazenamento original: o tipo deve coincidir.
            else if (!(p.byRef?p.type==arg.type:p.type.accepts(arg.type)))
                error(at,"tipo incompatível no argumento "+(i+1)+" de '"+id.lexeme()+"': esperado "+p.type);
        }
    }
    /** A estrutura de EXPR/SIMPLE/TERM já contém a precedência. Atribuições
     * por referência só aceitam identificadores sem operadores ou parênteses. */
    private Expr expr(SyntaxNode n,Scope s) {
        return switch(n.symbol()) {
            case "EXPR" -> {
                Expr lhs=expr(n.child(0),s); SyntaxNode tail=n.child(1);
                yield tail.empty()?lhs:binary(tail.child(0).token(),lhs,expr(tail.child(1),s));
            }
            case "SIMPLE","TERM" -> {
                boolean simple=n.symbol().equals("SIMPLE");
                Expr val=expr(n.child(simple?1:0),s);
                if (simple && !n.child(0).empty()) val=unary(n.child(0).token(),val);
                for (SyntaxNode t=n.child(simple?2:1);!t.empty();t=t.child(2))
                    val=binary(t.child(0).token(),val,expr(t.child(1),s));
                yield val;
            }
            case "FACTOR" -> {
                SyntaxNode f=n.child(0); Token tok=f.token();
                yield switch(f.symbol()) {
                    case "ID" -> variable(tok,s);
                    case "NUMBER" -> new Expr(tok.type()==TokenType.NUMERO_INTEIRO?INTEGER:REAL,false,true);
                    case "STRING" -> new Expr(STRING,false,true);
                    case "CHAR" -> new Expr(CHAR,false,true);
                    case "not" -> unary(tok,expr(n.child(1),s));
                    case "(" -> { Expr x=expr(n.child(1),s); yield new Expr(x.type,false,x.constant); }
                    default -> throw new IllegalStateException(f.symbol());
                };
            }
            default -> throw new IllegalStateException(n.symbol());
        };
    }
    private Expr unary(Token op,Expr r) {
        if (r.type==UNKNOWN) return INVALID;
        if (key(op).equals("not")?r.type==BOOLEAN:number(r.type)) return new Expr(r.type,false,r.constant);
        error(op,"operando incompatível com '"+op.lexeme()+"': "+r.type); return INVALID;
    }
    private Expr binary(Token op,Expr a,Expr b) {
        if (a.type==UNKNOWN || b.type==UNKNOWN) return INVALID; // evita erros em cascata
        boolean nums=number(a.type)&&number(b.type), same=a.type==b.type;
        ValueType ty=switch(key(op)) {
            case "+","-","*" -> nums?(a.type==REAL||b.type==REAL?REAL:INTEGER):UNKNOWN;
            case "/" -> nums?REAL:UNKNOWN;
            case "div","mod" -> a.type==INTEGER&&b.type==INTEGER?INTEGER:UNKNOWN;
            case "and","or" -> a.type==BOOLEAN&&b.type==BOOLEAN?BOOLEAN:UNKNOWN;
            case "=","<>" -> nums||same?BOOLEAN:UNKNOWN;
            case "<",">","<=",">=" -> nums||(same&&(a.type==STRING||a.type==CHAR))?BOOLEAN:UNKNOWN;
            default -> throw new IllegalStateException(op.lexeme());
        };
        if (ty==UNKNOWN) error(op,"operandos incompatíveis com '"+op.lexeme()+"': "+a.type+" e "+b.type);
        return new Expr(ty,false,a.constant&&b.constant);
    }
}
