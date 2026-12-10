package br.uesb.compiladores;

import br.uesb.compiladores.gui.*;
import java.awt.*;
import javax.swing.*;
import javax.swing.text.*;

/** Verifica o tema instalado, não apenas os valores declarados na paleta. */
public final class ThemeSelfTest {
    private static void check(boolean ok,String msg){if(!ok) throw new AssertionError(msg);}
    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Theme.install();
            var editor=new CodeEditor();
            String src="program demo;\nvar n: integer;\nbegin\n  /* if 99 */ if n > 2 then write(\"/* texto */\");\nend.";
            editor.setText(src); editor.highlight();
            check(src.equals(editor.source()),"realce alterou o conteúdo");
            String[] pieces={"program","demo","integer","/* if","if n",">","2 then","\"/* texto"};
            int[] colors={0x569CD6,0x9CDCFE,0x4EC9B0,0x6A9955,0xC586C0,0xD4D4D4,0xB5CEA8,0xCE9178};
            for(int i=0;i<pieces.length;i++){
                var attr=editor.getStyledDocument().getCharacterElement(src.indexOf(pieces[i])).getAttributes();
                check((StyleConstants.getForeground(attr).getRGB()&0xffffff)==colors[i],pieces[i]);
            }
            check(editor.getBackground().equals(new Color(0x1E1E1E)),"fundo");
            check(editor.getSelectionColor().equals(new Color(0x264F78)),"seleção");
            check(new JButton().getUI() instanceof Theme.FlatButton,"botões");
            check(new JTabbedPane().getUI() instanceof Theme.Tabs,"abas");
            check(new JScrollBar().getUI() instanceof Theme.Scroll,"rolagem");
            check(new JOptionPane().getBackground().equals(new Color(0x252526)),"diálogo");
        });
        // Também exercita todos os controles de navegação com o tema já instalado.
        TraceSelfTest.main(args);
        System.out.println("Tema Dark+ e realce conferidos.");
    }
}
