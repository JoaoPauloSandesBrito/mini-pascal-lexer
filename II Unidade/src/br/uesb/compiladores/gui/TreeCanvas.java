package br.uesb.compiladores.gui;

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import javax.swing.*;

/** A largura reservada a cada ramo é a soma dos filhos ou a largura do rótulo,
 * o que for maior. Assim ramos irmãos ocupam faixas horizontais disjuntas. */
final class TreeCanvas extends JPanel {
    static final class Box {
        final TreeViewNode node; final Rectangle rect; final Box parent;
        Box(TreeViewNode n, Rectangle r, Box p){node=n;rect=r;parent=p;}
    }
    final List<Box> boxes=new ArrayList<>();
    final Set<TreeViewNode> closed=Collections.newSetFromMap(new IdentityHashMap<>());
    List<TreeViewNode> roots=List.of(); TreeViewNode selected;
    Dimension world=new Dimension(1,1); double zoom=1;
    Consumer<TreeViewNode> pick=n->{};
    TreeCanvas(){
        setBackground(Theme.BG);setFont(Theme.CODE);
        MouseAdapter mouse=new MouseAdapter(){
            Point anchor;
            public void mousePressed(MouseEvent e){anchor=e.getLocationOnScreen();}
            public void mouseDragged(MouseEvent e){
                if(anchor==null)return;Point p=e.getLocationOnScreen();Rectangle r=getVisibleRect();
                r.translate(anchor.x-p.x,anchor.y-p.y);scrollRectToVisible(r);anchor=p;
            }
            public void mouseClicked(MouseEvent e){
                for(Box b:boxes)if(b.rect.contains(e.getX()/zoom,e.getY()/zoom)){
                    selected=b.node;pick.accept(selected);
                    if(e.getClickCount()==2){if(!closed.remove(selected))closed.add(selected);scheduleLayout();}
                    repaint();break;
                }
            }
            public void mouseWheelMoved(MouseWheelEvent e){scale(zoom*Math.pow(1.12,-e.getWheelRotation()));}
        };
        addMouseListener(mouse);addMouseMotionListener(mouse);addMouseWheelListener(mouse);
    }
    String label(TreeViewNode n){String s=n.label().replace('\n',' ');return (s.length()>48?s.substring(0,45)+"…":s)+(closed.contains(n)&&!n.children().isEmpty()?" [+]":"");}
    private long layoutRevision;
    void scheduleLayout(){
        long version=++layoutRevision;
        var copy=List.copyOf(roots);
        var snapshot=Collections.newSetFromMap(new IdentityHashMap<TreeViewNode,Boolean>());
        snapshot.addAll(closed);
        boxes.clear();repaint();
        // Medição e posicionamento podem percorrer milhares de nós: não bloquear a janela.
        TreeCanvas staging=new TreeCanvas();
        staging.roots=copy;staging.closed.addAll(snapshot);
        new javax.swing.SwingWorker<Void,Void>(){
            protected Void doInBackground(){staging.computeLayout();return null;}
            protected void done(){
                if(version!=layoutRevision)return;
                try{get();boxes.clear();boxes.addAll(staging.boxes);world=staging.world;sizeView();}
                catch(Exception e){javax.swing.JOptionPane.showMessageDialog(TreeCanvas.this,"Não foi possível desenhar a árvore: "+e.getMessage());}
            }
        }.execute();
    }
    void layoutTree(){computeLayout();sizeView();}
    void computeLayout(){
        boxes.clear(); var widths=new IdentityHashMap<TreeViewNode,Integer>();int x=16,h=60;
        for(var n:roots){measure(n,widths);place(n,null,x,14,widths);x+=widths.get(n)+14;}
        for(var b:boxes)h=Math.max(h,b.rect.y+52);
        world=new Dimension(Math.max(1,x),h);
    }
    int width(TreeViewNode n){return getFontMetrics(getFont()).stringWidth(label(n))+22;}
    int measure(TreeViewNode n,Map<TreeViewNode,Integer>w){
        int sum=0;if(!closed.contains(n))for(var c:n.children())sum+=measure(c,w)+12;
        int size=Math.max(width(n),sum-12);w.put(n,size);return size;
    }
    void place(TreeViewNode n,Box parent,int x,int y,Map<TreeViewNode,Integer>w){
        int span=w.get(n),width=width(n);
        Box box=new Box(n,new Rectangle(x+(span-width)/2,y,width,29),parent);boxes.add(box);
        if(closed.contains(n))return;
        int total=-12;for(var c:n.children())total+=w.get(c)+12;
        int left=x+(span-total)/2;
        for(var c:n.children()){place(c,box,left,y+64,w);left+=w.get(c)+12;}
    }
    void sizeView(){setPreferredSize(new Dimension((int)Math.ceil(world.width*zoom),(int)Math.ceil(world.height*zoom)));revalidate();repaint();}
    void scale(double value){zoom=Math.max(.002,Math.min(4,value));sizeView();}
    void fit(){Dimension d=((JViewport)getParent()).getExtentSize();scale(Math.min((double)d.width/world.width,(double)d.height/world.height));}
    void center(){if(boxes.isEmpty())return;Rectangle r=getVisibleRect();r.x=(int)(boxes.get(0).rect.getCenterX()*zoom)-r.width/2;r.y=0;scrollRectToVisible(r);}
    protected void paintComponent(Graphics g){super.paintComponent(g);draw((Graphics2D)g,zoom);}
    void draw(Graphics2D original,double factor){
        Graphics2D g=(Graphics2D)original.create();g.scale(factor,factor);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g.setFont(getFont());
        for(var b:boxes)if(b.parent!=null){Rectangle a=b.parent.rect,r=b.rect;g.setColor(Theme.EDGE);
            g.draw(new Line2D.Double(a.getCenterX(),a.getMaxY(),r.getCenterX(),r.y));}
        Rectangle clip=g.getClipBounds();
        for(var b:boxes){Rectangle r=b.rect;if(clip!=null&&!clip.intersects(r))continue;
            boolean active=b.node==selected;g.setColor(active?Theme.SELECT:Theme.PANEL);g.fillRoundRect(r.x,r.y,r.width,r.height,7,7);
            g.setColor(active?Theme.ACCENT:Theme.LINE);g.drawRoundRect(r.x,r.y,r.width,r.height,7,7);
            var n=b.node.origin();g.setColor(TreeViewNode.terminal(n)?CodeEditor.color(n.token()):Theme.KEY);
            g.drawString(label(b.node),r.x+10,r.y+20);}
        g.dispose();
    }
    // A exportação usa uma disposição separada, sem zoom nem ramos recolhidos.
    static void export(List<TreeViewNode> roots,File file)throws IOException{
        TreeCanvas canvas=new TreeCanvas();canvas.roots=roots;canvas.layoutTree();
        Dimension d=canvas.world;double k=Math.min(2,Math.sqrt(16000000.0/((double)d.width*d.height)));
        var img=new BufferedImage(Math.max(1,(int)Math.ceil(d.width*k)),Math.max(1,(int)Math.ceil(d.height*k)),BufferedImage.TYPE_INT_RGB);
        Graphics2D g=img.createGraphics();g.setColor(Theme.BG);g.fillRect(0,0,img.getWidth(),img.getHeight());canvas.draw(g,k);g.dispose();
        ImageIO.write(img,"PNG",file);
    }
}
