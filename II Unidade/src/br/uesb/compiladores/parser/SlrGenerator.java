package br.uesb.compiladores.parser;

import br.uesb.compiladores.parser.SlrTable.Action;
import br.uesb.compiladores.parser.SlrTable.Kind;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Constrói a coleção LR(0) canônica e as tabelas ACTION/GOTO pelo método SLR(1). */
public final class SlrGenerator {
    private record Item(int production, int dot) { }

    private final Grammar grammar;
    private final Map<String, Set<String>> first = new HashMap<>();
    private final Map<String, Set<String>> follow = new HashMap<>();
    private final Set<String> nullable = new LinkedHashSet<>();

    public SlrGenerator(Grammar grammar) {
        this.grammar = grammar;
    }

    public SlrTable generate() {
        computeFirstAndNullable();
        computeFollow();

        List<Set<Item>> states = new ArrayList<>();
        Map<Set<Item>, Integer> stateIds = new HashMap<>();
        Map<Integer, Map<String, Integer>> gotos = new LinkedHashMap<>();
        Deque<Integer> pending = new ArrayDeque<>();

        Set<Item> initial = closure(Set.of(new Item(0, 0)));
        states.add(initial);
        stateIds.put(initial, 0);
        pending.add(0);

        LinkedHashSet<String> symbols = new LinkedHashSet<>();
        symbols.addAll(grammar.terminals());
        symbols.remove(Grammar.EOF);
        symbols.addAll(grammar.nonTerminals());

        // Um conjunto de itens é um estado. GOTO desloca o ponto e fecha o
        // conjunto; se o resultado já existir, reutilizamos o mesmo número.
        while (!pending.isEmpty()) {
            int state = pending.removeFirst();
            for (String symbol : symbols) {
                Set<Item> target = goTo(states.get(state), symbol);
                if (target.isEmpty()) {
                    continue;
                }
                Integer targetId = stateIds.get(target);
                if (targetId == null) {
                    targetId = states.size();
                    states.add(target);
                    stateIds.put(target, targetId);
                    pending.add(targetId);
                }
                gotos.computeIfAbsent(state, ignored -> new LinkedHashMap<>()).put(symbol, targetId);
            }
        }

        Map<Integer, Map<String, Action>> actions = new LinkedHashMap<>();
        Map<Integer, Map<String, Integer>> nonTerminalGotos = new LinkedHashMap<>();
        for (int state = 0; state < states.size(); state++) {
            Map<String, Integer> transitions = gotos.getOrDefault(state, Map.of());
            for (Map.Entry<String, Integer> transition : transitions.entrySet()) {
                if (grammar.terminals().contains(transition.getKey())) {
                    putAction(actions, state, transition.getKey(), Action.shift(transition.getValue()));
                } else if (!transition.getKey().equals(Grammar.AUGMENTED_START)) {
                    nonTerminalGotos.computeIfAbsent(state, ignored -> new LinkedHashMap<>())
                            .put(transition.getKey(), transition.getValue());
                }
            }

            for (Item item : states.get(state)) {
                Production production = grammar.productions().get(item.production());
                if (item.dot() != production.right().size()) {
                    continue;
                }
                if (item.production() == 0) {
                    putAction(actions, state, Grammar.EOF, Action.accept());
                } else {
                    for (String terminal : follow.get(production.left())) {
                        // Em SLR, uma redução A -> α só entra nas colunas de FOLLOW(A).
                        putAction(actions, state, terminal, Action.reduce(item.production()));
                    }
                }
            }
        }
        return new SlrTable(actions, nonTerminalGotos, List.of(), states.size());
    }

    private void putAction(Map<Integer, Map<String, Action>> table, int state, String symbol,
                           Action incoming) {
        Map<String, Action> row = table.computeIfAbsent(state, ignored -> new LinkedHashMap<>());
        Action existing = row.get(symbol);
        if (existing == null || existing.equals(incoming)) {
            row.put(symbol, incoming);
            return;
        }
        // Um conflito é um erro da gramática, nunca uma escolha silenciosa.
        throw new IllegalStateException("Conflito SLR no estado " + state + " para '"
                + symbol + "': " + existing + " / " + incoming);
    }

    /** Fecha transitivamente os itens cujo ponto precede um não terminal. */
    private Set<Item> closure(Set<Item> seed) {
        LinkedHashSet<Item> result = new LinkedHashSet<>(seed);
        boolean changed;
        do {
            changed = false;
            for (Item item : List.copyOf(result)) {
                Production production = grammar.productions().get(item.production());
                if (item.dot() >= production.right().size()) continue;
                String symbol = production.right().get(item.dot());
                if (!grammar.nonTerminals().contains(symbol)) continue;
                for (int i = 0; i < grammar.productions().size(); i++) {
                    if (grammar.productions().get(i).left().equals(symbol)) {
                        changed |= result.add(new Item(i, 0));
                    }
                }
            }
        } while (changed);
        return Set.copyOf(result);
    }

    private Set<Item> goTo(Set<Item> state, String symbol) {
        LinkedHashSet<Item> shifted = new LinkedHashSet<>();
        for (Item item : state) {
            Production production = grammar.productions().get(item.production());
            if (item.dot() < production.right().size()
                    && production.right().get(item.dot()).equals(symbol)) {
                shifted.add(new Item(item.production(), item.dot() + 1));
            }
        }
        return shifted.isEmpty() ? Set.of() : closure(shifted);
    }

    private void computeFirstAndNullable() {
        // Aproximação por ponto fixo: propagar FIRST pelo prefixo anulável.
        for (String terminal : grammar.terminals()) {
            first.put(terminal, new LinkedHashSet<>(Set.of(terminal)));
        }
        for (String variable : grammar.nonTerminals()) {
            first.put(variable, new LinkedHashSet<>());
        }
        boolean changed;
        do {
            changed = false;
            for (Production production : grammar.productions()) {
                boolean allNullable = true;
                for (String symbol : production.right()) {
                    changed |= first.get(production.left()).addAll(first.get(symbol));
                    if (!nullable.contains(symbol)) {
                        allNullable = false;
                        break;
                    }
                }
                if (allNullable) changed |= nullable.add(production.left());
            }
        } while (changed);
    }

    private void computeFollow() {
        // Em A -> α B β, B recebe FIRST(β); se β anula, recebe também FOLLOW(A).
        for (String variable : grammar.nonTerminals()) {
            follow.put(variable, new LinkedHashSet<>());
        }
        follow.get(grammar.start()).add(Grammar.EOF);
        boolean changed;
        do {
            changed = false;
            for (Production production : grammar.productions()) {
                List<String> right = production.right();
                for (int i = 0; i < right.size(); i++) {
                    String variable = right.get(i);
                    if (!grammar.nonTerminals().contains(variable)) continue;
                    boolean suffixNullable = true;
                    for (int j = i + 1; j < right.size(); j++) {
                        String next = right.get(j);
                        changed |= follow.get(variable).addAll(first.get(next));
                        if (!nullable.contains(next)) {
                            suffixNullable = false;
                            break;
                        }
                    }
                    if (suffixNullable) {
                        changed |= follow.get(variable).addAll(follow.get(production.left()));
                    }
                }
            }
        } while (changed);
    }
}

