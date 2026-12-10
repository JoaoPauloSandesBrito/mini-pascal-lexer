package br.uesb.compiladores;

import br.uesb.compiladores.gui.MainFrame;
import br.uesb.compiladores.io.AnalysisFileService;
import br.uesb.compiladores.lexer.*;
import br.uesb.compiladores.parser.*;
import javax.swing.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

/** Sem argumentos abre a interface. No terminal, o modo padrão é o da Unidade II. */
public final class Main {
    private Main() {}
    public static void main(String[] args) {
        if (args.length == 0) {
            SwingUtilities.invokeLater(() -> {
                br.uesb.compiladores.gui.Theme.install();
                new MainFrame().setVisible(true);
            });
            return;
        }
        try { System.exit(run(args)); }
        catch (IOException | IllegalArgumentException ex) {
            System.err.println("Falha: " + ex.getMessage()); System.exit(1);
        }
    }
    private static int run(String[] args) throws IOException {
        String cmd = args[0];
        if (cmd.equals("--ajuda") && args.length == 1) {
            System.out.println("java -jar dist/MiniPascal.jar [--completo|--lexico] entrada.txt [saida.txt]");
            System.out.println("Opções: --verificar [pasta-do-projeto], --gramatica, --tabela. Sem argumentos: janela gráfica.");
            return 0;
        }
        if (cmd.equals("--verificar") && args.length <= 2) return verify(Path.of(args.length == 2 ? args[1] : "."));
        if (cmd.equals("--gramatica") && args.length == 1) {
            var p = Grammar.miniPascal().productions();
            for (int i = 0; i < p.size(); i++) System.out.println(i + ": " + p.get(i));
            return 0;
        }
        if (cmd.equals("--tabela") && args.length == 1) {
            SlrTable table = new SlrParser().table();
            // CSV em formato longo: a vírgula também é um terminal da gramática.
            System.out.println("estado,tabela,simbolo,acao,alvo");
            for (int state = 0; state < table.stateCount(); state++) {
                for (var e : new TreeMap<>(table.actions().getOrDefault(state,Map.of())).entrySet()) {
                    var a = e.getValue();
                    System.out.printf("%d,ACTION,\"%s\",%s,%s%n", state, e.getKey(), a.kind(),
                            a.kind() == SlrTable.Kind.ACCEPT ? "" : Integer.toString(a.value()));
                }
                for (var e : new TreeMap<>(table.transitions().getOrDefault(state,Map.of())).entrySet())
                    System.out.printf("%d,GOTO,\"%s\",GOTO,%d%n", state, e.getKey(), e.getValue());
            }
            return 0;
        }
        boolean lexical = cmd.equals("--lexico");
        int offset = lexical || cmd.equals("--completo") ? 1 : 0;
        if ((offset == 0 && cmd.startsWith("--")) || args.length <= offset || args.length > offset + 2)
            throw new IllegalArgumentException("uso inválido; consulte --ajuda");
        Path input = Path.of(args[offset]);
        String source = AnalysisFileService.read(input);
        String result;
        boolean ok;
        if (lexical) {
            List<Token> tokens = new Lexer(source).scanAll();
            result = tokens.stream().map(Token::outputLine).collect(Collectors.joining(System.lineSeparator()));
            ok = tokens.stream().noneMatch(Token::isError);
        } else {
            CompilerAnalysis analysis = CompilerAnalysis.run(source);
            result = analysis.summary(); ok = analysis.ok();
        }
        if (args.length == offset + 2) {
            Path target = Path.of(args[offset + 1]);
            if (Files.exists(target) && Files.isSameFile(input,target))
                throw new IOException("a saída não pode substituir o arquivo de entrada");
            Files.writeString(target, result + System.lineSeparator(), StandardCharsets.UTF_8);
        }
        System.out.println(result);
        return ok ? 0 : 2;
    }
    private static List<String> fixtures(Path folder) throws IOException {
        try (var contents = Files.list(folder)) {
            return contents.filter(Files::isRegularFile).map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".txt")).sorted().toList();
        }
    }
    private static String lines(String s) { return s.replace("\r\n","\n").replace('\r','\n').stripTrailing(); }
    /** O oráculo é externo: uma rejeição só passa se fase, posição e mensagem coincidirem. */
    private static int verify(Path base) throws IOException {
        Path sources = base.resolve("testes"), expected = base.resolve("esperados");
        List<String> names = fixtures(sources);
        if (names.size() < 5 || !names.equals(fixtures(expected)))
            throw new IOException("a suíte exige pares de entrada e resultado com os mesmos nomes");
        int passed = 0;
        for (String name : names) {
            CompilerAnalysis analysis = CompilerAnalysis.run(AnalysisFileService.read(sources.resolve(name)));
            String want = lines(AnalysisFileService.read(expected.resolve(name))), got = lines(analysis.summary());
            boolean same = want.equals(got) && analysis.ok() == want.equals("OK");
            if (same) passed++;
            System.out.println((same ? "[OK] " : "[DIVERGÊNCIA] ") + name);
            if (!same) System.out.println("Esperado: " + want + "\nObtido: " + got);
        }
        System.out.printf("%d/%d resultados conferem.%n", passed, names.size());
        return passed == names.size() ? 0 : 2;
    }
}
