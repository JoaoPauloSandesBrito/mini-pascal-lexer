package br.uesb.compiladores.gui;

import br.uesb.compiladores.CompilerAnalysis;
import java.util.List;
import java.util.ArrayList;
import java.util.HashMap;
import java.nio.file.*;
import javax.imageio.ImageIO;
import javax.swing.*;

/** Teste sem janela: compara as faixas no mesmo nível e lê o PNG gerado. */
public final class TreeGraphicsTest {
    public static void main(String[] args)throws Exception{
        var analysis=CompilerAnalysis.run(Files.readString(Path.of("testes/teste10_piloto.txt")));
        var roots=List.of(TreeViewNode.cst(analysis.syntax().root()));
        SwingUtilities.invokeAndWait(()->{
            Theme.install();TreeCanvas c=new TreeCanvas();c.roots=roots;c.layoutTree();
            var right=new HashMap<Integer,Integer>();int count=c.boxes.size();
            for(var b:c.boxes){
                if(right.getOrDefault(b.rect.y,-1)>=b.rect.x)throw new AssertionError("Sobreposição");
                right.put(b.rect.y,b.rect.x+b.rect.width);
            }
            c.closed.add(roots.get(0));c.layoutTree();
            if(count<20||c.boxes.size()!=1)throw new AssertionError("Recolhimento");
            var history=new ArrayList<br.uesb.compiladores.parser.ParseStep>();
            var a=CompilerAnalysis.run("program p; begin writeln; end.",history);
            var trace=new TracePanel();var panel=new TreePanel(new CodeEditor(),trace);
            panel.load(a,history,new TreePanel.Models(a,history));trace.load(history);trace.move(history.size()-1);
            panel.load(null,List.of(),null);
        });
        var path=Files.createTempFile("minipascal-arvore-", ".png");
        try {
            TreeCanvas.export(List.of(TreeViewNode.ast(analysis.syntax().root())),path.toFile());
            var image=ImageIO.read(path.toFile());
            if(image==null||image.getWidth()<400||image.getHeight()<200)throw new AssertionError("PNG");
            System.out.println("Layout, integração Swing e PNG: "+image.getWidth()+" × "+image.getHeight()+".");
        } finally {Files.deleteIfExists(path);}
    }
}
