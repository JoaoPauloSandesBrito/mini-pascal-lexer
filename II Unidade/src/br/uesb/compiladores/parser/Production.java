package br.uesb.compiladores.parser;

import java.util.List;

public record Production(String left, List<String> right) {
    public Production(String left, String... right) {
        this(left, List.of(right));
    }

    @Override
    public String toString() {
        return left + " -> " + (right.isEmpty() ? "ε" : String.join(" ", right));
    }
}

