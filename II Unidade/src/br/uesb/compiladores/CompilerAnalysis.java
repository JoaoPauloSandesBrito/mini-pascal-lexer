package br.uesb.compiladores;

import br.uesb.compiladores.lexer.Lexer;
import br.uesb.compiladores.lexer.Token;
import br.uesb.compiladores.parser.Diagnostic;
import br.uesb.compiladores.parser.ParseResult;
import br.uesb.compiladores.parser.SlrParser;
import br.uesb.compiladores.semantic.SemanticAnalyzer;
import br.uesb.compiladores.semantic.SemanticResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public record CompilerAnalysis(List<Token> tokens, ParseResult syntax, SemanticResult semantics) {
    public static CompilerAnalysis run(String source) {
        return run(source, null);
    }
    public static CompilerAnalysis run(String source, List<br.uesb.compiladores.parser.ParseStep> history) {
        // O léxico guarda sua posição até depois do último comentário ou quebra
        // de linha. Essa posição é onde o parser deve apontar um EOF inesperado.
        Lexer lexer = new Lexer(source);
        List<Token> tokens = lexer.scanAll();
        ParseResult syntax = Tables.PARSER.parse(tokens, lexer.nextToken(), history);
        // Não inferir significados sobre uma árvore recuperada de forma parcial.
        SemanticResult semantics = syntax.accepted() ? new SemanticAnalyzer().analyze(syntax.root())
                : new SemanticResult(Map.of(), List.of());
        return new CompilerAnalysis(tokens, syntax, semantics);
    }

    // A tabela é a mesma para todos os programas. As pilhas são locais a parse().
    private static final class Tables { private static final SlrParser PARSER = new SlrParser(); }

    public List<Diagnostic> diagnostics() {
        List<Diagnostic> all = new ArrayList<>(syntax.diagnostics());
        if (syntax.accepted()) all.addAll(semantics.diagnostics());
        return List.copyOf(all);
    }

    public boolean ok() {
        return syntax.accepted() && diagnostics().isEmpty();
    }

    public String summary() {
        if (ok()) return "OK";
        var messages = new java.util.StringJoiner(System.lineSeparator());
        messages.setEmptyValue("Programa não reconhecido.");
        for (Diagnostic diagnostic : diagnostics()) {
            messages.add(diagnostic.toString());
        }
        return messages.toString();
    }
}

