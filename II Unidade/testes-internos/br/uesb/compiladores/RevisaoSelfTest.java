package br.uesb.compiladores;

import br.uesb.compiladores.parser.*;
import java.util.List;
import static br.uesb.compiladores.parser.Diagnostic.Phase.*;

/** Regressões de estrutura e de escopo que um simples teste de aceitação não distingue. */
public final class RevisaoSelfTest {
    private static int checks;
    private static void expect(boolean value, String message) {
        checks++; if (!value) throw new AssertionError(message);
    }
    private static CompilerAnalysis run(String body) { return CompilerAnalysis.run(body); }
    private static void ok(String body) {
        var a = run(body); expect(a.ok(), a.summary() + " em " + body);
    }
    private static void rejected(String text, Diagnostic.Phase phase, String fragment) {
        var a = run(text);
        expect(!a.ok() && a.diagnostics().stream().anyMatch(d -> d.phase()==phase && d.message().contains(fragment)),
                "Esperado " + phase + "/" + fragment + "; obtido: " + a.summary());
    }
    public static void main(String[] args) {
        var parser = new SlrParser();
        expect(parser.table().stateCount()==149 && parser.table().conflicts().isEmpty(),"tabela da entrega");
        // Um gerador que simplesmente preferisse deslocar também passaria no teste de aceitação.
        boolean conflict = false;
        try {
            new SlrGenerator(new Grammar("S",List.of(new Production("S","S","S"),new Production("S","a")))).generate();
        } catch (IllegalStateException ex) { conflict = ex.getMessage().contains("Conflito SLR"); }
        expect(conflict,"a gramática deliberadamente ambígua deveria causar conflito");
        for (String loop : List.of("while i < 2 do ", "for i := 1 to 2 do ")) {
            var a=run("program p; var i: integer; begin if i = 1 then " + loop
                    + "if i = 0 then writeln(1) else writeln(2); end.");
            expect(a.ok(),a.summary());
            var outer=a.syntax().root().child(3).child(3).child(0).child(0);
            expect(outer.symbol().equals("OPEN") && outer.children().size()==4,"if exterior sem else");
            var middle=outer.child(3).child(0);
            var inner=middle.child(middle.children().size()-1);
            expect(inner.symbol().equals("CLOSED") && inner.child(4).symbol().equals("else"),"else do if interior");
        }
        ok("\uFEFFPrOgRaM p;\r\nvar x: integer;\rvar r:real;\r\nbegin r := x; end.");
        var eof=run("program p;\r\nbegin\r\n  writeln;\r\nend\r\n");
        expect(eof.diagnostics().stream().anyMatch(d -> d.phase()==SINTATICO && d.line()==5 && d.column()==1),
                "a posição de EOF deve incluir a nova linha final");
        var recovery=run("program p; begin x := 2 end.");
        expect(recovery.diagnostics().size()==1 && recovery.diagnostics().get(0).message().contains("falta ';'"),
                "inserção local sem diagnósticos derivados");
        expect(recovery.syntax().root()==null && recovery.semantics().symbols().isEmpty(),
                "árvore reparada não deve seguir para a fase semântica");
        var scope=run("program p; var x: integer; procedure q(x: real); begin writeln(x); end; begin q(x); end.");
        expect(scope.ok() && scope.semantics().symbols().get("p.x").type().name().equals("INTEGER")
                && scope.semantics().symbols().get("p.q.x").type().name().equals("REAL"),"sombreamento local");
        ok("program p; var r:real; procedure q(a,b:integer; var c:real); begin c:=a+b; end; begin q(1,2,r); end.");
        ok("program p; const a:=1; var b:integer; const c:=2*a; begin b:=c; end.");
        rejected("program p; begin end.",SINTATICO,"end");
        rejected("program p; var procedure: integer; begin writeln; end.",SINTATICO,"procedure");
        rejected("program p; procedure q(); begin writeln; end; begin q; end.",SINTATICO,")");
        rejected("program p; begin a:=1=2=3; end.",SINTATICO,"=");
        rejected("program p; begin @ writeln; end.",LEXICO,"desconhecido");
        rejected("program p; var r:real; const x:=r; begin writeln; end.",SEMANTICO,"expressão constante");
        rejected("program p; begin write(); end.",SEMANTICO,"ao menos um");
        rejected("program p; var r:real; begin r:=2 mod 2.5; end.",SEMANTICO,"operandos incompatíveis");
        rejected("program p; var i:integer; begin i:=2/2; end.",SEMANTICO,"INTEGER não recebe REAL");
        rejected("program p; var i:integer; procedure q(var x:integer); begin x:=0; end; begin q((i)); end.",
                SEMANTICO,"exige variável");
        rejected("program p; procedure q; begin r; end; procedure r; begin writeln; end; begin q; end.",
                SEMANTICO,"não foi declarado");
        rejected("program p; var i:integer; begin if (i+1) then i:=1; end.",SEMANTICO,"condição");
        rejected("program p; var x:integer; begin read(x+1); end.",SEMANTICO,"variável modificável");
        System.out.println("Revisão: " + checks + " verificações passaram.");
    }
}
