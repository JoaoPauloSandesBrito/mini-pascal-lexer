package br.uesb.compiladores.parser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class Grammar {
    public static final String EOF = "$";
    public static final String AUGMENTED_START = "S'";

    private final String start;
    private final List<Production> productions;
    private final Set<String> nonTerminals;
    private final Set<String> terminals;

    public Grammar(String start, List<Production> sourceProductions) {
        this.start = start;
        this.productions = new ArrayList<>();
        this.productions.add(new Production(AUGMENTED_START, start));
        this.productions.addAll(sourceProductions);

        LinkedHashSet<String> variables = new LinkedHashSet<>();
        variables.add(AUGMENTED_START);
        for (Production production : productions) {
            variables.add(production.left());
        }
        this.nonTerminals = Collections.unmodifiableSet(variables);

        LinkedHashSet<String> alphabet = new LinkedHashSet<>();
        for (Production production : productions) {
            for (String symbol : production.right()) {
                if (!variables.contains(symbol)) {
                    alphabet.add(symbol);
                }
            }
        }
        alphabet.add(EOF);
        this.terminals = Collections.unmodifiableSet(alphabet);
    }

    public String start() {
        return start;
    }

    public List<Production> productions() {
        return Collections.unmodifiableList(productions);
    }

    public Set<String> nonTerminals() {
        return nonTerminals;
    }

    public Set<String> terminals() {
        return terminals;
    }

    public static Grammar miniPascal() {
        List<Production> p = new ArrayList<>();
        add(p, "PROG", "program", "ID", ";", "BLOCK", ".");
        // Cada seção precisa de pelo menos uma declaração. Novas seções var
        // ou const podem aparecer antes dos procedimentos, na ordem da fonte.
        add(p, "BLOCK", "SECTIONS", "PROCS", "begin", "STMT_LIST", "end");
        add(p, "SECTIONS", "const", "CONST_LIST", "SECTIONS");
        add(p, "SECTIONS", "var", "DECL_LIST", "SECTIONS");
        add(p, "SECTIONS");
        add(p, "CONST_LIST", "CONST_DECL", "CONST_LIST");
        add(p, "CONST_LIST", "CONST_DECL");
        add(p, "CONST_DECL", "ID", ":=", "EXPR", ";");

        add(p, "DECL_LIST", "DECL", "DECL_LIST");
        add(p, "DECL_LIST", "DECL");
        add(p, "DECL", "ID_LIST", ":", "TYPE", ";");
        add(p, "ID_LIST", "ID", "ID_TAIL");
        add(p, "ID_TAIL", ",", "ID", "ID_TAIL");
        add(p, "ID_TAIL");
        add(p, "TYPE", "integer");
        add(p, "TYPE", "real");
        add(p, "TYPE", "char");
        add(p, "TYPE", "string");

        add(p, "PROCS", "PROC_DECL", "PROCS");
        add(p, "PROCS");
        add(p, "PROC_DECL", "procedure", "ID", "PARAMS_OPT", ";", "BLOCK", ";");
        add(p, "PARAMS_OPT", "(", "PARAM_LIST", ")");
        add(p, "PARAMS_OPT");
        add(p, "PARAM_LIST", "PARAM", "PARAM_TAIL");
        add(p, "PARAM_TAIL", ";", "PARAM", "PARAM_TAIL");
        add(p, "PARAM_TAIL");
        add(p, "PARAM", "VAR_OPT", "ID_LIST", ":", "TYPE");
        add(p, "VAR_OPT", "var");
        add(p, "VAR_OPT");

        add(p, "STMT_LIST", "STMT", ";", "STMT_LIST");
        add(p, "STMT_LIST", "STMT", ";");
        // Um else só pode transpor um ramo fechado. O estado aberto se propaga
        // através de while/for; begin/end e repeat/until fecham o seu corpo.
        add(p, "STMT", "CLOSED");
        add(p, "STMT", "OPEN");
        add(p, "CLOSED", "ID", ":=", "EXPR");
        add(p, "CLOSED", "ID", "CALL_OPT");
        add(p, "CLOSED", "begin", "STMT_LIST", "end");
        add(p, "CLOSED", "repeat", "STMT_LIST", "until", "EXPR");
        add(p, "OPEN", "if", "EXPR", "then", "STMT");
        for (String kind : List.of("CLOSED", "OPEN")) {
            add(p, kind, "if", "EXPR", "then", "CLOSED", "else", kind);
            add(p, kind, "while", "EXPR", "do", kind);
            add(p, kind, "for", "ID", "FOR_INIT", "EXPR", "to", "EXPR", "do", kind);
        }
        add(p, "FOR_INIT", ":=");
        add(p, "FOR_INIT", "="); // grafia do programa Piloto no enunciado
        add(p, "CALL_OPT", "(", "ARGS_OPT", ")");
        add(p, "CALL_OPT");
        add(p, "ARGS_OPT", "ARG_LIST");
        add(p, "ARGS_OPT");
        add(p, "ARG_LIST", "EXPR", "ARG_TAIL");
        add(p, "ARG_TAIL", ",", "EXPR", "ARG_TAIL");
        add(p, "ARG_TAIL");

        add(p, "EXPR", "SIMPLE", "REL_OPT");
        add(p, "REL_OPT", "REL_OP", "SIMPLE");
        add(p, "REL_OPT");
        for (String op : List.of("=", "<", ">", "<>", "<=", ">=")) {
            add(p, "REL_OP", op);
        }
        add(p, "SIMPLE", "SIGN_OPT", "TERM", "ADD_TAIL");
        add(p, "SIGN_OPT", "+");
        add(p, "SIGN_OPT", "-");
        add(p, "SIGN_OPT");
        add(p, "ADD_TAIL", "ADD_OP", "TERM", "ADD_TAIL");
        add(p, "ADD_TAIL");
        add(p, "ADD_OP", "+");
        add(p, "ADD_OP", "-");
        add(p, "ADD_OP", "or");
        add(p, "TERM", "FACTOR", "MUL_TAIL");
        add(p, "MUL_TAIL", "MUL_OP", "FACTOR", "MUL_TAIL");
        add(p, "MUL_TAIL");
        add(p, "MUL_OP", "*");
        add(p, "MUL_OP", "/");
        add(p, "MUL_OP", "div");
        add(p, "MUL_OP", "mod");
        add(p, "MUL_OP", "and");
        add(p, "FACTOR", "NUMBER");
        add(p, "FACTOR", "ID");
        add(p, "FACTOR", "STRING");
        add(p, "FACTOR", "CHAR");
        add(p, "FACTOR", "(", "EXPR", ")");
        add(p, "FACTOR", "not", "FACTOR");
        return new Grammar("PROG", p);
    }

    private static void add(List<Production> productions, String left, String... right) {
        productions.add(new Production(left, right));
    }
}

