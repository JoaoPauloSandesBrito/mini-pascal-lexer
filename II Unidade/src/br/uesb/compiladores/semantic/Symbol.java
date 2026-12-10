package br.uesb.compiladores.semantic;

public record Symbol(String name, Kind kind, ValueType type, int line) {
    public enum Kind { CONSTANT, VARIABLE, PARAMETER, PROCEDURE }
}

