package br.uesb.compiladores.parser;

import java.util.List;
import java.util.Map;

public record SlrTable(
        Map<Integer, Map<String, Action>> actions,
        Map<Integer, Map<String, Integer>> transitions,
        List<String> conflicts,
        int stateCount) {

    public enum Kind { SHIFT, REDUCE, ACCEPT }

    public record Action(Kind kind, int value) {
        public static Action shift(int state) {
            return new Action(Kind.SHIFT, state);
        }

        public static Action reduce(int production) {
            return new Action(Kind.REDUCE, production);
        }

        public static Action accept() {
            return new Action(Kind.ACCEPT, 0);
        }
    }
}

