package br.uesb.compiladores.parser;

import java.util.*;

/** Uma operação real. As pilhas estão na ordem base → topo (topo à direita). */
public record ParseStep(int number, Op op, Config before, Config after, String action,
                        String production, String goTo, String description, List<SyntaxNode> forest, SyntaxNode pending) {
    public enum Op { INICIAL, SHIFT, REDUCE, GOTO, ACCEPT, ERROR }

    /** Cada pilha é uma cópia. A entrada é compartilhada entre passos:
     * uma lista imutável por versão e um cursor, sem copiar todos os sufixos. */
    public record Config(List<Integer> states, List<String> symbols, List<String> input, int cursor) {
        public Config {
            states = List.copyOf(states);
            symbols = List.copyOf(symbols);
            input = List.copyOf(input);
        }
        public List<String> remaining() { return input.subList(cursor, input.size()); }
        public String lookahead() { return input.get(cursor); }
    }

    /** Observador opcional: nunca consulta ACTION/GOTO nem escolhe a próxima operação. */
    static final class Recorder {
        private final List<ParseStep> steps;
        private List<String> input;
        private Config previous;
        SyntaxNode pending; // Pai já reduzido, ainda não empilhado por GOTO.

        Recorder(List<ParseStep> steps, List<String> input) {
            this.steps = steps;
            steps.clear();
            this.input = List.copyOf(input);
        }
        void inserted(int cursor) {
            var amended = new ArrayList<>(input);
            amended.add(cursor, "; [inserido]");
            input = List.copyOf(amended);
        }
        void log(Op op, Deque<Integer> states, Deque<SyntaxNode> nodes, int cursor,
                 String action, String production, String goTo, String description) {
            var stateCopy = new ArrayList<Integer>();
            states.descendingIterator().forEachRemaining(stateCopy::add);
            var symbolCopy = new ArrayList<String>();
            nodes.descendingIterator().forEachRemaining(n -> symbolCopy.add(n.symbol()));
            Config next = new Config(stateCopy, symbolCopy, input, cursor);
            var ordered = new ArrayList<SyntaxNode>();
            nodes.descendingIterator().forEachRemaining(ordered::add);
            steps.add(new ParseStep(steps.size()+1, op, previous == null ? next : previous,
                    next, action, production, goTo, description, List.copyOf(ordered), op == Op.REDUCE ? pending : null));
            previous = next;
        }
    }
}
