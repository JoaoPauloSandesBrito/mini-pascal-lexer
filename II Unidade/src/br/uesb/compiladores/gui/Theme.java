package br.uesb.compiladores.gui;

import br.uesb.compiladores.parser.ParseStep.Op;
import java.awt.*;
import java.util.*;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.plaf.*;
import javax.swing.plaf.basic.*;
import javax.swing.plaf.metal.*;

/** Paleta única. O Metal clássico evita que o tema nativo repinte controles
 * claros no Windows; os diálogos Swing herdam os mesmos padrões da janela. */
public final class Theme {
    private Theme() {}
    static final ColorUIResource BG=c(0x1E1E1E), PANEL=c(0x252526), BAR=c(0x333333),
        EDGE=c(0x707070), FIELD=c(0x3C3C3C), LINE=c(0x454545), TEXT=c(0xD4D4D4), MUTED=c(0x858585),
        ACCENT=c(0x007ACC), SELECT=c(0x264F78), HOVER=c(0x2A2D2E), WHITE=c(0xFFFFFF),
        KEY=c(0x569CD6), ID=c(0x9CDCFE), TYPE=c(0x4EC9B0), NUMBER=c(0xB5CEA8),
        STRING=c(0xCE9178), COMMENT=c(0x6A9955), CONTROL=c(0xC586C0),
        ERROR=c(0xF44747), WARN=c(0xCCA700);
    private static ColorUIResource c(int rgb) { return new ColorUIResource(rgb); }

    private static FontUIResource font(String preferred,String fallback,int size) {
        Font f=new Font(preferred,Font.PLAIN,size);
        return new FontUIResource(f.getFamily().equalsIgnoreCase(preferred)?f:new Font(fallback,Font.PLAIN,size));
    }
    static final FontUIResource UI=font("Segoe UI",Font.SANS_SERIF,13),
            CODE=font("Consolas",Font.MONOSPACED,14);

    static Color operation(Op op) {
        return switch(op) { case SHIFT -> KEY; case REDUCE -> STRING; case GOTO -> CONTROL;
            case ACCEPT -> TYPE; case ERROR -> ERROR; default -> TEXT; };
    }
    private static void defaults(Object value,String keys) {
        for(String key:keys.split(" ")) UIManager.put(key,value);
    }
    public static void install() {
        MetalLookAndFeel.setCurrentTheme(new DefaultMetalTheme() {
            protected ColorUIResource getPrimary1(){return LINE;}
            protected ColorUIResource getPrimary2(){return SELECT;}
            protected ColorUIResource getPrimary3(){return HOVER;}
            protected ColorUIResource getSecondary1(){return LINE;}
            protected ColorUIResource getSecondary2(){return FIELD;}
            protected ColorUIResource getSecondary3(){return PANEL;}
            protected ColorUIResource getBlack(){return TEXT;}
            protected ColorUIResource getWhite(){return BG;}
            public ColorUIResource getFocusColor(){return ACCENT;}
        });
        try { UIManager.setLookAndFeel(new MetalLookAndFeel()); }
        catch(UnsupportedLookAndFeelException e){throw new IllegalStateException(e);}
        for(Object key:new ArrayList<>(UIManager.getLookAndFeelDefaults().keySet()))
            if(key instanceof String k && k.toLowerCase(Locale.ROOT).endsWith("font")) UIManager.put(k,UI);
        defaults(CODE,"TextArea.font TextPane.font Table.font");
        defaults(PANEL,"Panel.background OptionPane.background Menu.background MenuItem.background PopupMenu.background MenuBar.background FileChooser.background TableHeader.background TabbedPane.background ToolTip.background");
        defaults(BG,"TextArea.background TextPane.background Viewport.background Table.background List.background Tree.background ScrollBar.track TabbedPane.selected");
        defaults(FIELD,"TextField.background PasswordField.background FormattedTextField.background ComboBox.background Button.background ScrollBar.thumb");
        defaults(TEXT,"Label.foreground Button.foreground TextField.foreground TextArea.foreground TextPane.foreground Menu.foreground MenuItem.foreground OptionPane.messageForeground ToolTip.foreground Table.foreground TableHeader.foreground ComboBox.foreground List.foreground Tree.textForeground TitledBorder.titleColor TabbedPane.foreground");
        defaults(SELECT,"TextArea.selectionBackground TextPane.selectionBackground TextField.selectionBackground Table.selectionBackground List.selectionBackground Tree.selectionBackground ComboBox.selectionBackground Menu.selectionBackground MenuItem.selectionBackground Button.select");
        defaults(WHITE,"TextArea.selectionForeground TextPane.selectionForeground TextField.selectionForeground Table.selectionForeground List.selectionForeground Tree.selectionForeground Menu.selectionForeground MenuItem.selectionForeground ComboBox.selectionForeground");
        defaults(TEXT,"TextPane.caretForeground TextArea.caretForeground TextField.caretForeground");
        defaults(MUTED,"Label.disabledForeground Button.disabledText");
        defaults(LINE,"Table.gridColor SplitPane.background Separator.foreground ScrollBar.thumbShadow ScrollBar.thumbHighlight");
        defaults(new BorderUIResource.LineBorderUIResource(LINE),"ScrollPane.border Table.scrollPaneBorder PopupMenu.border");
        UIManager.put("Table.rowHeight",24); UIManager.put("SplitPane.dividerSize",5);
        UIManager.put("ScrollBarUI",Scroll.class.getName());
        UIManager.put("OptionPane.warningIcon",notice(WARN,"!"));
        UIManager.put("OptionPane.errorIcon",notice(ERROR,"!"));
        UIManager.put("OptionPane.questionIcon",notice(KEY,"?"));
        UIManager.put("OptionPane.informationIcon",notice(KEY,"i"));
        UIManager.put("ButtonUI",FlatButton.class.getName());
        UIManager.put("TabbedPaneUI",Tabs.class.getName());
        UIManager.put("Button.border",new BorderUIResource.CompoundBorderUIResource(
                BorderFactory.createLineBorder(LINE),new EmptyBorder(5,10,5,10)));
    }
    private static Icon notice(Color color,String symbol) {
        return new Icon() {
            public int getIconWidth(){return 28;}
            public int getIconHeight(){return 28;}
            public void paintIcon(Component c,Graphics g,int x,int y){
                Graphics copy=g.create();
                try {
                    copy.setColor(color); copy.drawOval(x+2,y+2,23,23);
                    copy.setFont(UI.deriveFont(Font.BOLD,16f));
                    copy.drawString(symbol,x+14-copy.getFontMetrics().stringWidth(symbol)/2,y+19);
                } finally { copy.dispose(); }
            }
        };
    }
    public static class FlatButton extends BasicButtonUI {
        public static ComponentUI createUI(JComponent c){return new FlatButton();}
        protected void installDefaults(AbstractButton b){super.installDefaults(b); b.setRolloverEnabled(true);}
        public void paint(Graphics g,JComponent c){
            AbstractButton b=(AbstractButton)c;
            Color normal=b.getBackground();
            g.setColor(b.getModel().isPressed()?SELECT:b.isRolloverEnabled() && b.getModel().isRollover()?
                    (normal.equals(ACCENT)?SELECT:HOVER):normal);
            g.fillRect(0,0,c.getWidth(),c.getHeight()); super.paint(g,c);
            if(b.hasFocus()){g.setColor(ACCENT);g.drawRect(1,1,c.getWidth()-3,c.getHeight()-3);}
        }
    }
    public static class Scroll extends BasicScrollBarUI {
        public static ComponentUI createUI(JComponent c){return new Scroll();}
        protected void paintTrack(Graphics g,JComponent c,Rectangle r){
            g.setColor(PANEL);g.fillRect(r.x,r.y,r.width,r.height);
        }
        protected void paintThumb(Graphics g,JComponent c,Rectangle r){
            g.setColor(isThumbRollover()?MUTED:LINE);
            g.fillRect(r.x+2,r.y+2,Math.max(0,r.width-4),Math.max(0,r.height-4));
        }
    }
    public static class Tabs extends BasicTabbedPaneUI {
        public static ComponentUI createUI(JComponent c){return new Tabs();}
        protected void paintTabBorder(Graphics g,int place,int i,int x,int y,int w,int h,boolean selected){
            if(selected){g.setColor(ACCENT);g.fillRect(x,y+h-2,w,2);}
        }
        protected void paintTabBackground(Graphics g,int place,int i,int x,int y,int w,int h,boolean selected){
            g.setColor(selected?BG:(i==getRolloverTab()?HOVER:PANEL));g.fillRect(x,y,w,h);
        }
    }
}
