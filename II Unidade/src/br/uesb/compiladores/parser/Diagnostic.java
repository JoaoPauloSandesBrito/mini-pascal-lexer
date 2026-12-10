package br.uesb.compiladores.parser;

public record Diagnostic(Phase phase, int line, int column, String message) {
    public enum Phase { LEXICO, SINTATICO, SEMANTICO }

    @Override
    public String toString() {
        return phase + " [linha " + line + ", coluna " + column + "]: " + message;
    }
}

