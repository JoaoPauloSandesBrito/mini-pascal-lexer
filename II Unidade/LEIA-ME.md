# Mini_Pascal · Compiladores · II unidade

Analisador sintático SLR(1) e semântico em Java. Entrada: programa Mini_Pascal em texto UTF-8. Saída: `OK` ou mensagens com fase, linha e coluna. O programa **analisa** a entrada; não a executa.

## Abrir no Windows

1. Extraia todo o ZIP e mantenha suas pastas juntas.
2. Em um terminal, confira `java -version`. Use Java **de desktop**, versão 17 ou posterior, disponível no PATH. O Java não está incluído.
3. Abra **executar.bat**. Na janela, escolha **Abrir .txt** → um arquivo de `testes` → **Analisar**. A aba **Diagnósticos** apresenta o resultado; **Tokens** e **Símbolos** permitem inspecionar a análise.
4. Para começar a demonstração, use `teste07_parametros.txt`. A saída deve ser `OK`. **Salvar diagnóstico** grava a saída em texto; não modifica o programa aberto.

Há um único programa para abrir: `dist/MiniPascal.jar`. O arquivo `executar.bat` apenas inicia esse JAR; não gera outro nem exige JDK ou IDE. Sem o iniciador, o comando `java -jar dist/MiniPascal.jar` abre a mesma janela.

## Usar no terminal

Na pasta que contém `executar.bat`:

```text
java -jar dist/MiniPascal.jar testes/teste07_parametros.txt
java -jar dist/MiniPascal.jar testes/teste04_erro_sintatico.txt saida.txt
java -jar dist/MiniPascal.jar --verificar
```

O primeiro imprime `OK`. O segundo grava e exibe o erro sintático com a posição em que foi detectado. O último compara os 20 programas com os arquivos de `esperados` e termina com `20/20 resultados conferem.` Uma rejeição prevista conta como acerto nesse modo. Para um programa isolado: retorno 0 = aceito; 2 = rejeitado; 1 = falha de uso ou arquivo. Com `--lexico`, o JAR lista somente os pares lexema–token, como na primeira unidade. O caminho de saída é opcional; sem ele nada é gravado.

## Conteúdo

| Caminho | Uso |
| --- | --- |
| `docs/Relatorio_II_Unidade.pdf` e `.tex` | Artigo para impressão e fonte editável. |
| `docs/Apresentacao_II_Unidade.pdf` e `.tex` | Slides Beamer para projeção e fonte editável. |
| `docs/Roteiro_Apresentacao.txt` | Ensaio da demonstração, com os arquivos e as respostas esperadas. |
| `docs/gramatica.txt` e `docs/tabela-slr.csv` | Produções numeradas (0 = aumentada) e tabela ACTION/GOTO em formato longo. |
| `src/br/uesb/compiladores` | Java: léxico, gerador SLR, parser, semântica, interface e CLI. |
| `dist/MiniPascal.jar` | Aplicação compilada para Java 17. |
| `testes` e `esperados` | 20 entradas e 20 resultados correspondentes. |
| `testes-internos` | Verificações do léxico, da tabela, da árvore e da semântica; usadas na recompilação. |
| `desenvolvimento/recompilar.bat` | Opcional: exige JDK 17+, recompila os fontes, roda os testes e atualiza o JAR. |

Os fontes LaTeX são independentes. Abra cada `.tex` como documento principal no Overleaf ou rode `pdflatex` duas vezes para cada um. Não exigem imagens, scripts nem a opção shell-escape. A autoria fica no comando `\autores` de cada documento.

## Aparência do editor

A interface usa a paleta Dark+ definida em `gui/Theme.java`. O editor
(`gui/CodeEditor.java`) colore os tokens e comentários sem alterar o texto.
Consolas é usada para código e tabelas; Segoe UI, para os controles.
Se uma fonte não estiver instalada, o Java usa uma alternativa local.
Na aba de rastreamento, a ação conserva seu rótulo e uma faixa da sua cor
mesmo quando a linha está selecionada.

## Rastreamento SLR(1)

Clique em **Analisar** e abra **Rastreamento SLR(1)**. A tabela mostra a configuração
antes de cada operação; selecione uma linha para comparar o antes e o depois.
O topo das pilhas fica à direita e o lookahead à esquerda da entrada. O realce
indica o que saiu ou entrou. Entradas longas aparecem abreviadas na tabela;
o painel inferior mostra a sequência completa.

Use Primeiro, Anterior, Próximo e Último ou reproduza automaticamente a uma das
quatro velocidades. O teste 01 mostra uma análise aceita; o 04 mostra a inserção
de um ponto e vírgula. ACCEPT após recuperação não apaga o diagnóstico. A aba
acompanha a sintaxe: tokens já rejeitados pelo léxico não entram na pilha.

**Arquivos:** SlrParser registra decisões reais em ParseStep; CompilerAnalysis
habilita o registro a pedido da janela MainFrame. TracePanel cuida da navegação
e das cores. TraceSelfTest confere o histórico e os controles. A execução pelo
terminal continua sem o custo de armazenar o histórico.

## Conferência

Para acompanhar uma chamada como `somar(3, total)` no código, comece por
`CompilerAnalysis.run`, que reúne as fases. Em `Lexer.nextToken`, os nomes
e os delimitadores viram tokens. `SlrParser.parse` usa a tabela construída
por `SlrGenerator.generate` para montar a árvore. Na fase seguinte,
`SemanticAnalyzer.declareProcedure` registra a assinatura e `call`
compara cada argumento com o parâmetro correspondente. O teste 07 mostra
uma chamada válida; o 14 isola o caso em que falta uma variável modificável.

A gramática tem 85 produções de linguagem mais a aumentada. O gerador constrói 149 estados LR(0) sem conflito; se duas ações competirem pela mesma célula, interrompe a geração. A exportação pode ser repetida com `--gramatica` e `--tabela`.

As nove entradas aceitas são 01–03 e 07–12. As onze rejeições são 04–06 e 13–20. O diagnóstico sintático aponta o token que revelou o erro; por isso um ponto e vírgula ausente no fim de uma linha pode ser detectado no começo da próxima. Se houver erro léxico ou sintático, a fase semântica não é executada.

Verificação realizada com OpenJDK 21 em Linux, sobre o JAR distribuído. Foram exercitados os 20 pares e 59 verificações internas. A interface gráfica e os lançadores de Windows precisam ser experimentados no computador de apresentação.

## Árvore Sintática

Após Analisar, escolha CST, AST ou Construção passo a passo. A CST inclui ε e mantém a ordem da gramática. A AST retira pontuação e agrupa operadores pela precedência. Em entradas rejeitadas, a aba identifica a floresta parcial, mesmo se a recuperação alcançou ACCEPT. O histórico usa o mesmo passo da aba Rastreamento. Em REDUCE, o pai à direita aguarda o GOTO.

Clique para inspecionar o nó e destacar o fonte; dê duplo clique para recolher o ramo. Arraste para navegar e use a roda para zoom. O menu Visualização ajusta a escala, centraliza, abre tela cheia (Esc retorna) e exporta PNG sem cortes ou colapsos. O PNG usa até 2× e reduz a escala acima de 16 megapixels. No modo passo a passo exporta a floresta daquele instante. Tipos são exibidos para literais e declarações identificáveis; um traço indica ausência de informação.

Arquivos: SlrParser e ParseStep guardam referências reais; TreeViewNode organiza as projeções; TreeCanvas posiciona e desenha os nós; TreePanel controla a navegação. MainFrame analisa em segundo plano, TracePanel compartilha a seleção e TreeSelfTest valida as duas árvores.
