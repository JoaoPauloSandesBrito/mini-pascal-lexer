package br.uesb.compiladores.semantic;

public enum ValueType {
    INTEGER, REAL, CHAR, STRING, BOOLEAN, UNKNOWN;

    public boolean accepts(ValueType other) {
        if (this == UNKNOWN || other == UNKNOWN) return true;
        if (this == REAL && other == INTEGER) return true;
        return this == other;
    }
}

