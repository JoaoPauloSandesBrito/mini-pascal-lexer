package br.uesb.compiladores.parser;

import java.util.List;

public record ParseResult(boolean accepted, List<Diagnostic> diagnostics, int reductions, SyntaxNode root) {
    public String summary() {
        if (accepted && diagnostics.isEmpty()) {
            return "OK";
        }
        return diagnostics.stream().map(Diagnostic::toString).reduce((a, b) -> a + System.lineSeparator() + b)
                .orElse("Programa não reconhecido.");
    }
}

