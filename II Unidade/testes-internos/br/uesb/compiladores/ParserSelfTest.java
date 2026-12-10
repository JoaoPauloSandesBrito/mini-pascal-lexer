package br.uesb.compiladores;

import br.uesb.compiladores.lexer.Lexer;
import br.uesb.compiladores.parser.ParseResult;
import br.uesb.compiladores.parser.SlrParser;

public final class ParserSelfTest {
    private static int checks;

    public static void main(String[] args) {
        SlrParser parser = new SlrParser();
        expect(parser.table().stateCount() > 50, "coleção canônica LR(0) construída");
        acceptsMinimalProgram(parser);
        acceptsDeclarationsAndExpressions(parser);
        acceptsControlStructures(parser);
        rejectsMissingSemicolon(parser);
        System.out.println("Testes SLR passaram (" + checks + " verificações; "
                + parser.table().stateCount() + " estados; "
                + parser.table().conflicts().size() + " conflito(s)).");
    }

    private static void acceptsMinimalProgram(SlrParser parser) {
        expect(parse(parser, "program p; begin write(); end.").accepted(), "programa mínimo");
    }

    private static void acceptsDeclarationsAndExpressions(SlrParser parser) {
        String source = """
                program calculo;
                const limite := 10;
                var x, y: real;
                    contador: integer;
                begin
                    x := 24.40e-04;
                    y := (x + limite) / 2.0;
                    write("resultado", y);
                end.
                """;
        ParseResult result = parse(parser, source);
        expect(result.accepted(), "declarações, constantes e expressões: " + result.summary());
    }

    private static void acceptsControlStructures(SlrParser parser) {
        String source = """
                program controle;
                var x: integer;
                begin
                    x := 0;
                    while x < 10 do x := x + 1;
                    if x = 10 then write(x) else write(0);
                    repeat x := x - 1; until x = 0;
                    for x := 1 to 5 do write(x);
                end.
                """;
        ParseResult result = parse(parser, source);
        expect(result.accepted(), "estruturas de controle: " + result.summary());
    }

    private static void rejectsMissingSemicolon(SlrParser parser) {
        ParseResult result = parse(parser, "program erro; begin x := 1 end.");
        expect(!result.accepted(), "ausência de ponto e vírgula");
        expect(!result.diagnostics().isEmpty(), "mensagem de erro sintático");
    }

    private static ParseResult parse(SlrParser parser, String source) {
        return parser.parse(new Lexer(source).scanAll());
    }

    private static void expect(boolean condition, String description) {
        checks++;
        if (!condition) throw new AssertionError("Falhou: " + description);
    }
}

