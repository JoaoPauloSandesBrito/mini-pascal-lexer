package br.uesb.compiladores.gui;

import br.uesb.compiladores.parser.*;
import java.util.*;

/** Cada nó visual mantém a origem concreta; a projeção nunca modifica a CST. */
public record TreeViewNode(String label, SyntaxNode origin, List<TreeViewNode> children) {
    public TreeViewNode { children=List.copyOf(children); }
    static final Set<String> NONTERMINALS=Grammar.miniPascal().nonTerminals();
    static boolean terminal(SyntaxNode n){return !NONTERMINALS.contains(n.symbol());}
    static String leaf(SyntaxNode n){
        String text=n.token().lexeme();
        return n.symbol().equalsIgnoreCase(text)?text:n.symbol()+" · "+text;
    }
    public static TreeViewNode cst(SyntaxNode n){ return cst(n,new IdentityHashMap<>()); }
    static TreeViewNode cst(SyntaxNode n,Map<SyntaxNode,TreeViewNode> cache){
        var known=cache.get(n);if(known!=null)return known;
        if(terminal(n)){var leaf=new TreeViewNode(leaf(n),n,List.of());cache.put(n,leaf);return leaf;}
        var kids=n.children().stream().map(c -> cst(c,cache)).toList();
        if(kids.isEmpty()) kids=List.of(new TreeViewNode("ε",n,List.of()));
        var view=new TreeViewNode(n.symbol(),n,kids);cache.put(n,view);return view;
    }
    private static TreeViewNode node(String label,SyntaxNode n,TreeViewNode... children){
        return new TreeViewNode(label,n,List.of(children));
    }
    public static TreeViewNode ast(SyntaxNode n){return project(n).get(0);}
    private static List<TreeViewNode> project(SyntaxNode n){
        if(terminal(n)) return switch(n.symbol()){
            case "ID","NUMBER","STRING","CHAR","real","integer","string","char" -> List.of(node(n.token().lexeme(),n));
            default -> List.of();
        };
        if(n.empty())return List.of();
        String name=n.symbol();
        if(name.equals("SIMPLE")||name.equals("TERM")){
            boolean simple=name.equals("SIMPLE");
            TreeViewNode value=ast(n.child(simple?1:0));
            if(simple&&!n.child(0).empty()) value=node(n.child(0).token().lexeme(),n,value);
            // A cauda concreta é recursiva à direita; a operação é associativa à esquerda.
            for(var tail=n.child(simple?2:1);!tail.empty();tail=tail.child(2))
                value=node(tail.child(0).token().lexeme(),n,value,ast(tail.child(1)));
            return List.of(value);
        }
        if(name.equals("EXPR")&&!n.child(1).empty())
            return List.of(node(n.child(1).token().lexeme(),n,ast(n.child(0)),ast(n.child(1).child(1))));
        if(name.equals("FACTOR")&&n.child(0).symbol().equals("not"))
            return List.of(node("not",n,ast(n.child(1))));
        String label=switch(name){
            case "PROG" -> "Programa"; case "BLOCK" -> "Bloco"; case "DECL" -> "Variáveis";
            case "CONST_DECL" -> "Constante"; case "PROC_DECL" -> "Procedimento";
            case "PARAM" -> n.child(0).empty()?"Parâmetro":"Parâmetro var";
            case "CLOSED","OPEN" -> n.child(0).symbol().equals("ID")?
                    (n.child(1).symbol().equals(":=")?":=":"Chamada"):n.child(0).symbol();
            default -> null;
        };
        var kids=new ArrayList<TreeViewNode>();
        for(var child:n.children())kids.addAll(project(child));
        return label==null?kids:List.of(new TreeViewNode(label,n,kids));
    }
}
