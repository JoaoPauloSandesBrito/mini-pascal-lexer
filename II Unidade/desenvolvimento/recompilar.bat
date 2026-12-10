@echo off
setlocal
pushd "%~dp0.." || exit /b 1
where javac.exe >nul 2>nul || goto :jdk
where jar.exe >nul 2>nul || goto :jdk
set "MPBUILD=desenvolvimento\build\%RANDOM%-%RANDOM%"
if exist "%MPBUILD%" goto :falha
mkdir "%MPBUILD%\classes" || goto :falha
mkdir "%MPBUILD%\tests" || goto :falha
set "MPPKG=br\uesb\compiladores"
javac --release 17 -encoding UTF-8 -proc:none -sourcepath src -d "%MPBUILD%\classes" "src\%MPPKG%\Main.java" || goto :falha
javac --release 17 -encoding UTF-8 -proc:none -cp "%MPBUILD%\classes" -d "%MPBUILD%\tests" "testes-internos\%MPPKG%\LexerSelfTest.java" "testes-internos\%MPPKG%\ParserSelfTest.java" "testes-internos\%MPPKG%\SemanticSelfTest.java" "testes-internos\%MPPKG%\RevisaoSelfTest.java" "testes-internos\%MPPKG%\TraceSelfTest.java" "testes-internos\%MPPKG%\ThemeSelfTest.java" "testes-internos\%MPPKG%\TreeSelfTest.java" "testes-internos\%MPPKG%\TreeGraphicsTest.java" || goto :falha
for %%T in (LexerSelfTest ParserSelfTest SemanticSelfTest RevisaoSelfTest ThemeSelfTest TreeSelfTest) do (
  java -cp "%MPBUILD%\classes;%MPBUILD%\tests" br.uesb.compiladores.%%T || goto :falha
)
java -cp "%MPBUILD%\classes;%MPBUILD%\tests" br.uesb.compiladores.gui.TreeGraphicsTest || goto :falha
jar --create --file "%MPBUILD%\MiniPascal.jar" --main-class br.uesb.compiladores.Main -C "%MPBUILD%\classes" . || goto :falha
java -jar "%MPBUILD%\MiniPascal.jar" --verificar || goto :falha
if not exist dist mkdir dist
copy /y "%MPBUILD%\MiniPascal.jar" "dist\MiniPascal.jar" >nul || goto :falha
echo JAR atualizado. Intermediarios: %MPBUILD%
popd
exit /b 0
:jdk
echo Para recompilar, instale um JDK 17 ou superior e confira o PATH.
:falha
echo O JAR de distribuicao nao foi atualizado pela compilacao.
popd
exit /b 1
