package br.uesb.compiladores.parser;

import br.uesb.compiladores.lexer.Token;
import java.util.List;

/** Um terminal guarda seu token; uma redução guarda as partes da produção.
 * Em produções vazias, o token da frente fornece uma posição para diagnóstico. */
public record SyntaxNode(String symbol, Token token, List<SyntaxNode> children) {
    public SyntaxNode { children = List.copyOf(children); }
    public SyntaxNode child(int index) { return children.get(index); }
    public boolean empty() { return children.isEmpty(); }
}
