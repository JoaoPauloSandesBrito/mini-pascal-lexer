package br.uesb.compiladores.parser;

import br.uesb.compiladores.lexer.Token;
import br.uesb.compiladores.lexer.TokenType;
import br.uesb.compiladores.parser.Diagnostic.Phase;
import br.uesb.compiladores.parser.SlrTable.Action;
import br.uesb.compiladores.parser.SlrTable.Kind;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import static br.uesb.compiladores.parser.ParseStep.Op.*;

/** Executa deslocamentos e reduções usando as tabelas SLR(1) geradas. */
public final class SlrParser {
    private static final Set<String> CONTEXT_KEYWORDS = Set.of("procedure");

    private final Grammar grammar;
    private final SlrTable table;

    public SlrParser() {
        this.grammar = Grammar.miniPascal();
        this.table = new SlrGenerator(grammar).generate();
    }

    public SlrTable table() {
        return table;
    }

    public ParseResult parse(List<Token> rawTokens) {
        return parse(rawTokens,eofToken(rawTokens));
    }

    public ParseResult parse(List<Token> rawTokens, Token eof) {
        return parse(rawTokens, eof, null);
    }

    public ParseResult parse(List<Token> rawTokens, Token eof, List<ParseStep> history) {
        List<Diagnostic> diagnostics = new ArrayList<>();
        List<InputSymbol> input = adapt(rawTokens, diagnostics);
        input.add(new InputSymbol(Grammar.EOF, eof));

        // Pilhas paralelas: cada símbolo reconhecido tem um nó e um estado.
        // Só o estado inicial não corresponde a um nó da árvore.
        Deque<Integer> states = new ArrayDeque<>();
        Deque<SyntaxNode> nodes = new ArrayDeque<>();
        states.push(0);
        int cursor = 0;
        int reductions = 0;
        boolean accepted = false;
        Set<String> emittedErrors = new HashSet<>();

        var trace = history == null ? null : new ParseStep.Recorder(history, input.stream()
                .map(i -> i.symbol().equals(Grammar.EOF) ? "$" : i.token().lexeme()).toList());
        if (trace != null) trace.log(INICIAL, states, nodes, cursor, "INICIAL", "", "", "Estado inicial; nenhum token consumido.");
        while (cursor < input.size()) {
            int state = states.peek();
            InputSymbol current = input.get(cursor);
            Action action = table.actions().getOrDefault(state, Map.of()).get(current.symbol());

            if (action == null) {
                Set<String> expected = new TreeSet<>(table.actions().getOrDefault(state, Map.of()).keySet());
                String key = current.token().line() + ":" + current.token().column();
                String failure = trace == null ? "" : "Estado " + state + ", encontrado '" + printable(current)
                        + "' (" + key + "); esperado: " + String.join(" | ", expected) + ". ";
                if (emittedErrors.add(key)) {
                    // Uma seção "var" ou "const" vazia deixa só a palavra-chave
                    // no topo. Retirá-la conserva o início real do próximo bloco.
                    if (!nodes.isEmpty() && Set.of("var","const").contains(nodes.peek().symbol())
                            && expected.equals(Set.of("ID"))
                            && Set.of("begin","procedure","var","const").contains(current.symbol())) {
                        var stack = states.iterator(); stack.next();
                        if (stack.hasNext() && table.actions().getOrDefault(stack.next(),Map.of()).containsKey(current.symbol())) {
                            diagnostics.add(new Diagnostic(Phase.SINTATICO, current.token().line(), current.token().column(),
                                    "a seção '" + nodes.peek().symbol() + "' exige pelo menos uma declaração"));
                            states.pop(); nodes.pop();
                            if (trace != null) trace.log(ERROR, states, nodes, cursor, "ERROR", "", "", failure + "Retira a seção vazia.");
                            continue;
                        }
                    }
                    boolean blockEnd = current.symbol().equals("end") || current.symbol().equals("until");
                    // Só sugerir ';' se a pilha de estados realmente aceitar a inserção
                    // e puder retomar o símbolo atual. A árvore reparada nunca vai à semântica.
                    if (blockEnd && resumesAfterSemicolon(states, current.symbol())) {
                        diagnostics.add(new Diagnostic(Phase.SINTATICO, current.token().line(), current.token().column(),
                                "falta ';' antes de '" + current.token().lexeme() + "'"));
                        input.add(cursor, new InputSymbol(";", new Token(TokenType.SIMBOLO_ESPECIAL, ";",
                                current.token().line(), current.token().column())));
                        if (trace != null) {
                            trace.inserted(cursor);
                            trace.log(ERROR, states, nodes, cursor, "ERROR", "", "", failure + "Insere ';' para recuperar.");
                        }
                        continue;
                    }
                    boolean splitElse = current.symbol().equals("else") && cursor > 0
                            && input.get(cursor - 1).symbol().equals(";");
                    String message = splitElse ? "'else' sem 'if' aberto; não separe os ramos com ';'"
                            : "encontrado '" + printable(current) + "'; esperado: " + String.join(" | ", expected);
                    diagnostics.add(new Diagnostic(Phase.SINTATICO, current.token().line(), current.token().column(), message));
                }
                boolean atEnd = current.symbol().equals(Grammar.EOF);
                if (!atEnd) cursor++;
                if (trace != null) trace.log(ERROR, states, nodes, cursor, "ERROR", "", "",
                        failure + (atEnd ? "Interrompe no fim da entrada." : "Descarta o token."));
                if (atEnd) break;
                continue;
            }

            if (action.kind() == Kind.SHIFT) {
                states.push(action.value());
                nodes.push(new SyntaxNode(current.symbol(), current.token(), List.of()));
                cursor++;
                if (trace != null) trace.log(SHIFT, states, nodes, cursor, "SHIFT " + action.value(), "", "",
                        "Consome '" + printable(current) + "' e empilha o estado " + action.value() + ".");
            } else if (action.kind() == Kind.REDUCE) {
                Production production = grammar.productions().get(action.value());
                // Ao desempilhar, os filhos aparecem da direita para a esquerda.
                ArrayDeque<SyntaxNode> children = new ArrayDeque<>();
                for (int i = 0; i < production.right().size(); i++) {
                    states.pop();
                    children.addFirst(nodes.pop());
                }
                SyntaxNode parent = new SyntaxNode(production.left(),
                        children.isEmpty() ? current.token() : children.peek().token(), List.copyOf(children));
                if (trace != null) trace.pending = parent;
                int origin = states.peek();
                Integer target = table.transitions().getOrDefault(origin, Map.of()).get(production.left());
                String rule = trace == null ? "" : production.toString();
                String transition = trace == null ? "" : "(" + origin + ", " + production.left() + ") → " + target;
                if (trace != null) trace.log(REDUCE, states, nodes, cursor, "REDUCE " + action.value(), rule, transition,
                        "Retira " + production.right().size() + " par(es) símbolo/estado; não consome a entrada.");
                if (target == null) {
                    diagnostics.add(new Diagnostic(Phase.SINTATICO, current.token().line(), current.token().column(),
                            "falha interna na transição GOTO para " + production.left()));
                    if (trace != null) trace.log(ERROR, states, nodes, cursor, "ERROR", rule, "", "Transição GOTO ausente.");
                    break;
                }
                states.push(target);
                nodes.push(parent);
                reductions++;
                if (trace != null) trace.log(GOTO, states, nodes, cursor, "GOTO", rule, transition,
                        "Empilha " + production.left() + " e o estado " + target + "; mantém o lookahead.");
            } else {
                accepted = true;
                if (trace != null) trace.log(ACCEPT, states, nodes, cursor, "ACCEPT", "", "",
                        diagnostics.isEmpty() ? "Programa reconhecido pela sintaxe." : "Fim alcançado após erros; consulte Diagnósticos.");
                break;
            }
        }
        boolean clean = accepted && diagnostics.isEmpty();
        return new ParseResult(clean, List.copyOf(diagnostics), reductions, clean ? nodes.peek() : null);
    }

    private List<InputSymbol> adapt(List<Token> tokens, List<Diagnostic> diagnostics) {
        List<InputSymbol> result = new ArrayList<>();
        for (Token token : tokens) {
            if (token.type() == TokenType.ERRO_LEXICO) {
                diagnostics.add(new Diagnostic(Phase.LEXICO, token.line(), token.column(),
                        token.message() + " ('" + token.lexeme() + "')"));
                continue;
            }
            String lower = token.lexeme().toLowerCase(Locale.ROOT);
            String symbol = switch (token.type()) {
                case IDENTIFICADOR -> CONTEXT_KEYWORDS.contains(lower) ? lower : "ID";
                case NUMERO_INTEIRO, NUMERO_REAL -> "NUMBER";
                case CONSTANTE_STRING -> "STRING";
                case CONSTANTE_CHAR -> "CHAR";
                case EOF -> Grammar.EOF;
                default -> lower;
            };
            result.add(new InputSymbol(symbol, token));
        }
        return result;
    }

    private boolean resumesAfterSemicolon(Deque<Integer> states, String current) {
        Deque<Integer> copy = new ArrayDeque<>(states);
        for (String symbol : List.of(";", current)) {
            while (true) {
                Action action = table.actions().getOrDefault(copy.peek(), Map.of()).get(symbol);
                if (action == null) return false;
                if (action.kind() == Kind.SHIFT) { copy.push(action.value()); break; }
                if (action.kind() == Kind.ACCEPT) return false;
                Production p = grammar.productions().get(action.value());
                for (int i = 0; i < p.right().size(); i++) copy.pop();
                copy.push(table.transitions().get(copy.peek()).get(p.left()));
            }
        }
        return true;
    }

    private Token eofToken(List<Token> tokens) {
        if (tokens.isEmpty()) return new Token(TokenType.EOF, "", 1, 1);
        Token last = tokens.get(tokens.size() - 1);
        return new Token(TokenType.EOF, "", last.line(), last.column() + Math.max(1, last.lexeme().length()));
    }

    private String printable(InputSymbol symbol) {
        return symbol.symbol().equals(Grammar.EOF) ? "fim de arquivo" : symbol.token().lexeme();
    }

    private record InputSymbol(String symbol, Token token) { }
}

