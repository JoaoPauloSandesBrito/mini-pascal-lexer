package br.uesb.compiladores.gui;

import br.uesb.compiladores.lexer.*;
import java.awt.*;
import java.util.*;
import javax.swing.*;
import javax.swing.event.*;
import javax.swing.text.*;

/** A cor é um atributo de apresentação: nenhuma substituição é feita no fonte. */
public final class CodeEditor extends JTextPane {
    private static final Set<String> TYPES=Set.of("integer","real","char","string");
    private static final Set<String> FLOW=Set.of("if","then","else","while","do","repeat","until","for","to");
    private final javax.swing.Timer pending=new javax.swing.Timer(90,e -> highlight());
    public CodeEditor() {
        setFont(Theme.CODE); setMargin(new Insets(10,12,10,12));
        // A tabulação mantém a largura de quatro espaços do editor original.
        float width=getFontMetrics(Theme.CODE).charWidth(' ')*4f;
        TabStop[] stops=new TabStop[128];
        for(int i=0;i<stops.length;i++) stops[i]=new TabStop((i+1)*width);
        var paragraph=new SimpleAttributeSet();
        StyleConstants.setTabSet(paragraph,new TabSet(stops));
        getStyledDocument().setParagraphAttributes(0,0,paragraph,false);
        pending.setRepeats(false);
        getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e){pending.restart();}
            public void removeUpdate(DocumentEvent e){pending.restart();}
            public void changedUpdate(DocumentEvent e){/* Só a formatação mudou. */}
        });
    }
    // Como no editor original, linhas longas podem ser percorridas na horizontal.
    @Override public boolean getScrollableTracksViewportWidth() {
        return getParent() instanceof JViewport viewport
                && getUI().getPreferredSize(this).width <= viewport.getExtentSize().width;
    }
    public String source() {
        try {return getDocument().getText(0,getDocument().getLength());}
        catch(BadLocationException e){throw new IllegalStateException(e);}
    }
    public void highlight() {
        pending.stop();
        String source=source();
        // Relaciona as posições (linha,coluna) do léxico com os offsets do documento.
        var starts=new ArrayList<Integer>(); starts.add(source.startsWith("\uFEFF")?1:0);
        for(int i=0;i<source.length();i++){
            if(source.charAt(i)=='\r' && i+1<source.length() && source.charAt(i+1)=='\n') i++;
            if(source.charAt(i)=='\n'||source.charAt(i)=='\r') starts.add(i+1);
        }
        paint(0,source.length(),Theme.TEXT);
        int end=starts.get(0);
        for(Token t:new Lexer(source).scanAll()){
            int start=starts.get(t.line()-1)+t.column()-1;
            comments(source,end,start);
            // Lexemas podem conter quebras normalizadas pelo lexer (comentário sem fechamento).
            int length=t.lexeme().length();
            if(t.isError() && t.lexeme().startsWith("/*")) length=source.length()-start;
            paint(start,length,color(t)); end=start+length;
        }
        comments(source,end,source.length());
    }
    // Comentários válidos são ignorados pelo lexer. Só procuramos nos intervalos
    // entre tokens, de modo que "/*" dentro de uma string nunca abre comentário.
    private void comments(String s,int from,int to) {
        while(from+1<to){
            if(!s.startsWith("/*",from)){from++;continue;}
            int close=s.indexOf("*/",from+2);
            int end=close<0?to:Math.min(to,close+2);
            paint(from,end-from,Theme.COMMENT); from=end;
        }
    }
    static Color color(Token t) {
        String word=t.lexeme().toLowerCase(Locale.ROOT);
        if(TYPES.contains(word)) return Theme.TYPE;
        if(FLOW.contains(word)) return Theme.CONTROL;
        if(word.equals("procedure")) return Theme.KEY;
        if(word.equals("div")) return Theme.TEXT;
        return switch(t.type()){
            case PALAVRA_RESERVADA -> Theme.KEY; case IDENTIFICADOR -> Theme.ID;
            case NUMERO_INTEIRO,NUMERO_REAL -> Theme.NUMBER;
            case CONSTANTE_CHAR,CONSTANTE_STRING -> Theme.STRING;
            case ERRO_LEXICO -> word.startsWith("/*")?Theme.COMMENT:Theme.ERROR;
            default -> Theme.TEXT;
        };
    }
    private void paint(int start,int length,Color color) {
        if(length<=0)return;
        var a=new SimpleAttributeSet(); StyleConstants.setForeground(a,color);
        getStyledDocument().setCharacterAttributes(start,length,a,true);
    }
}
