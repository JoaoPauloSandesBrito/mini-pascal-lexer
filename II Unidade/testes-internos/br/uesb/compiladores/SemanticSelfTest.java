package br.uesb.compiladores;

public final class SemanticSelfTest {
    private static int checks;

    public static void main(String[] args) {
        acceptsCompatibleProgram();
        reportsUndeclaredVariable();
        reportsDuplicateDeclaration();
        reportsAssignmentToConstant();
        reportsIncompatibleAssignment();
        System.out.println("Testes semânticos passaram (" + checks + " verificações).");
    }

    private static void acceptsCompatibleProgram() {
        CompilerAnalysis analysis = CompilerAnalysis.run("""
                program ok;
                var i: integer;
                    r: real;
                begin
                    i := 2;
                    r := i + 3.5;
                end.
                """);
        expect(analysis.ok(), "programa semanticamente correto: " + analysis.summary());
    }

    private static void reportsUndeclaredVariable() {
        CompilerAnalysis analysis = CompilerAnalysis.run("program p; begin x := 1; end.");
        expect(contains(analysis, "não foi declarado"), "variável não declarada");
    }

    private static void reportsDuplicateDeclaration() {
        CompilerAnalysis analysis = CompilerAnalysis.run("""
                program p;
                var x: integer;
                    x: real;
                begin x := 1; end.
                """);
        expect(contains(analysis, "já declarado"), "declaração duplicada");
    }

    private static void reportsAssignmentToConstant() {
        CompilerAnalysis analysis = CompilerAnalysis.run("""
                program p;
                const limite := 10;
                begin limite := 2; end.
                """);
        expect(contains(analysis, "constante"), "atribuição a constante");
    }

    private static void reportsIncompatibleAssignment() {
        CompilerAnalysis analysis = CompilerAnalysis.run("""
                program p;
                var x: integer;
                begin x := 2.5; end.
                """);
        expect(contains(analysis, "incompatível"), "real atribuído a integer");
    }

    private static boolean contains(CompilerAnalysis analysis, String fragment) {
        return analysis.diagnostics().stream().anyMatch(d -> d.message().contains(fragment));
    }

    private static void expect(boolean condition, String description) {
        checks++;
        if (!condition) throw new AssertionError("Falhou: " + description);
    }
}

