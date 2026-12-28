package com.dom.waitmonitor;

import java.awt.*;
import java.awt.geom.*;
import java.util.*;
import java.util.List;
import java.util.function.*;
import javax.swing.*;
import javax.swing.plaf.basic.*;

/** The parts the windows are made of, in the style of the SwingBench tools. Colours are read as each part paints. */
final class Ui {
    private Ui() { }

    static Font font(float delta,int style) {
        Font base=UIManager.getFont("Label.font");
        if(base==null) base=new Font(Font.DIALOG,Font.PLAIN,13);
        return base.deriveFont(style,base.getSize2D()+delta);
    }
    static Font mono(float size) { return new Font(Font.MONOSPACED,Font.PLAIN,Math.round(size)); }
    static Graphics2D smooth(Graphics graphics) {
        Graphics2D g=(Graphics2D)graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE);
        Object desktop=Toolkit.getDefaultToolkit().getDesktopProperty("awt.font.desktophints");
        if(desktop instanceof Map<?,?> hints) g.addRenderingHints(hints);
        else g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        return g;
    }
    static String clip(String text,FontMetrics metrics,int width) {
        if(metrics.stringWidth(text)<=width) return text;
        int end=text.length();
        while(end>0 && metrics.stringWidth(text.substring(0,end)+"\u2026")>width) end--;
        return text.substring(0,end)+"\u2026";
    }
    static javax.swing.border.Border pad(int top,int left,int bottom,int right) { return BorderFactory.createEmptyBorder(top,left,bottom,right); }

    // -- Text -----------------------------------------------------------------

    /** Names come from configuration and the database, so text is never read as HTML. */
    static class Text extends JLabel {
        private final Supplier<Color> colour;
        private final Supplier<Font> face;
        Text(String text,Supplier<Font> face,Supplier<Color> colour) {
            this.face=face; this.colour=colour;
            putClientProperty("html.disable",Boolean.TRUE);
            setText(text); setFont(face.get());
        }
        @Override public Color getForeground() { return colour==null ? super.getForeground() : colour.get(); }
        @Override public void updateUI() { super.updateUI(); if(face!=null) setFont(face.get()); }
        /** Long names give way and end in an ellipsis. */
        @Override public Dimension getMinimumSize() { return new Dimension(20,super.getMinimumSize().height); }
    }
    static Text text(String text,float delta,int style) { return new Text(text,()->font(delta,style),()->Theme.now().text()); }
    static Text muted(String text,float delta) { return new Text(text,()->font(delta,Font.PLAIN),()->Theme.now().muted()); }

    // -- Surfaces -------------------------------------------------------------

    /** A plain area, with a hairline on the sides named (any of "tblr"). */
    static class Surface extends JPanel {
        private final Supplier<Color> fill;
        private final String lines;
        Surface(LayoutManager layout,Supplier<Color> fill,String lines) { super(layout); this.fill=fill; this.lines=lines; setOpaque(true); }
        @Override public Color getBackground() { return fill==null ? super.getBackground() : fill.get(); }
        @Override protected void paintComponent(Graphics g) {
            g.setColor(getBackground()); g.fillRect(0,0,getWidth(),getHeight());
            g.setColor(Theme.now().border());
            if(lines.contains("t")) g.fillRect(0,0,getWidth(),1);
            if(lines.contains("b")) g.fillRect(0,getHeight()-1,getWidth(),1);
            if(lines.contains("l")) g.fillRect(0,0,1,getHeight());
            if(lines.contains("r")) g.fillRect(getWidth()-1,0,1,getHeight());
        }
    }
    static JPanel clear(LayoutManager layout) { JPanel panel=new JPanel(layout); panel.setOpaque(false); return panel; }
    static JPanel row(int gap,Component... parts) {
        JPanel row=clear(null);
        row.setLayout(new BoxLayout(row,BoxLayout.LINE_AXIS));
        for(int i=0;i<parts.length;i++) {
            if(i>0) row.add(Box.createHorizontalStrut(gap));
            ((JComponent)parts[i]).setAlignmentY(0.5f);
            row.add(parts[i]);
        }
        return row;
    }
    /** A rounded card holding one part of a view. */
    static class Card extends JPanel {
        Card(LayoutManager layout) { super(layout); setOpaque(false); setBorder(pad(14,16,14,16)); }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g=smooth(graphics);
            Shape shape=new RoundRectangle2D.Float(.5f,.5f,getWidth()-1f,getHeight()-1f,12,12);
            g.setColor(Theme.now().card()); g.fill(shape);
            g.setColor(Theme.now().border()); g.draw(shape); g.dispose();
        }
    }
    static JPanel heading(JComponent title,JComponent note,JComponent right) {
        JPanel line=clear(new BorderLayout(16,0));
        JPanel left=clear(new BorderLayout(10,0));
        left.add(title,BorderLayout.WEST); if(note!=null) left.add(note,BorderLayout.CENTER);
        line.add(left,BorderLayout.CENTER); if(right!=null) line.add(right,BorderLayout.EAST);
        return line;
    }
    /** Gives a dialog's content its width, and the height it needs at that width: wrapped text only knows its height once laid out. */
    static void fix(JComponent content,int width) {
        content.setSize(width,1000); layOut(content);
        content.setPreferredSize(new Dimension(width,content.getPreferredSize().height));
    }
    private static void layOut(Container container) {
        container.doLayout(); for(Component child:container.getComponents()) if(child instanceof Container inner) layOut(inner);
    }
    static JComponent separator() {
        JComponent line=new JComponent() {
            @Override protected void paintComponent(Graphics g) { g.setColor(Theme.now().border()); g.fillRect(0,0,1,getHeight()); }
        };
        Dimension size=new Dimension(1,30);
        line.setPreferredSize(size); line.setMinimumSize(size); line.setMaximumSize(size);
        return line;
    }
    static JScrollPane scroll(JComponent view,Supplier<Color> fill) {
        JScrollPane scroll=new JScrollPane(view,JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,JScrollPane.HORIZONTAL_SCROLLBAR_NEVER) {
            @Override public void updateUI() { super.updateUI(); setBorder(pad(0,0,0,0)); }
            @Override protected JViewport createViewport() {
                return new JViewport() { @Override public Color getBackground() { return fill.get(); } };
            }
        };
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        return scroll;
    }

    /** Children one below another, each the full width; follows the width of a scroll pane. */
    static final class Column extends JPanel implements Scrollable {
        Column(int gap) { super(new Stack(gap)); setOpaque(false); }
        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        public int getScrollableUnitIncrement(Rectangle visible,int orientation,int direction) { return 18; }
        public int getScrollableBlockIncrement(Rectangle visible,int orientation,int direction) { return visible.height; }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() { return false; }
    }
    private record Stack(int gap) implements LayoutManager {
        public void addLayoutComponent(String name,Component component) { }
        public void removeLayoutComponent(Component component) { }
        public Dimension preferredLayoutSize(Container parent) {
            Insets in=parent.getInsets(); int width=0,height=0;
            for(Component child:parent.getComponents()) if(child.isVisible()) {
                Dimension size=child.getPreferredSize();
                width=Math.max(width,size.width); height+=(height==0 ? 0 : gap)+size.height;
            }
            return new Dimension(width+in.left+in.right,height+in.top+in.bottom);
        }
        public Dimension minimumLayoutSize(Container parent) { return new Dimension(0,preferredLayoutSize(parent).height); }
        public void layoutContainer(Container parent) {
            Insets in=parent.getInsets(); int y=in.top;
            for(Component child:parent.getComponents()) if(child.isVisible()) {
                int height=child.getPreferredSize().height;
                child.setBounds(in.left,y,parent.getWidth()-in.left-in.right,height); y+=height+gap;
            }
        }
    }
    /** Two children side by side. Below the width given, the second one is left out. */
    record Pair(double share,int gap,int narrowest) implements LayoutManager {
        public void addLayoutComponent(String name,Component component) { }
        public void removeLayoutComponent(Component component) { }
        public Dimension preferredLayoutSize(Container parent) {
            Dimension a=size(parent.getComponent(0)),b=size(parent.getComponent(1));
            return new Dimension(a.width+gap+b.width,Math.max(a.height,b.height));
        }
        private static Dimension size(Component child) { return child.isVisible() ? child.getPreferredSize() : new Dimension(); }
        public Dimension minimumLayoutSize(Container parent) { return new Dimension(200,preferredLayoutSize(parent).height); }
        public void layoutContainer(Container parent) {
            int width=parent.getWidth(),height=parent.getHeight();
            boolean both=width>=narrowest && parent.getComponent(1).isVisible();
            int first=both ? (int)Math.round((width-gap)*share) : width;
            parent.getComponent(0).setBounds(0,0,first,height);
            parent.getComponent(1).setBounds(first+gap,0,both ? width-first-gap : 0,height);
        }
    }

    /** A component drawn by hand, which screen readers know by its accessible name. */
    static class Drawn extends JComponent {
        @Override public javax.accessibility.AccessibleContext getAccessibleContext() {
            if(accessibleContext==null) accessibleContext=new AccessibleJComponent() {
                @Override public javax.accessibility.AccessibleRole getAccessibleRole() { return javax.accessibility.AccessibleRole.LABEL; }
            };
            return accessibleContext;
        }
    }

    // -- Status and figures ---------------------------------------------------

    enum Tone { GOOD, BAD, QUIET }
    static final class Pill extends Drawn {
        private Tone tone=Tone.QUIET;
        private String text="";
        private final boolean large;
        Pill(boolean large) { this.large=large; }
        void show(Tone tone,String text) {
            if(tone==this.tone && text.equals(this.text)) return;
            this.tone=tone; this.text=text; getAccessibleContext().setAccessibleName(text); revalidate(); repaint();
        }
        private Font face() { return font(large ? 0 : -2,Font.BOLD); }
        @Override public Dimension getPreferredSize() { return new Dimension(getFontMetrics(face()).stringWidth(text)+(large ? 36 : 28),large ? 28 : 20); }
        @Override public Dimension getMaximumSize() { return getPreferredSize(); }
        @Override public Dimension getMinimumSize() { return getPreferredSize(); }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g=smooth(graphics); Theme.Palette p=Theme.now();
            Shape shape=new RoundRectangle2D.Float(.5f,.5f,getWidth()-1f,getHeight()-1f,getHeight(),getHeight());
            g.setColor(tone==Tone.GOOD ? p.okFill() : tone==Tone.BAD ? p.badFill() : p.track()); g.fill(shape);
            g.setColor(tone==Tone.GOOD ? p.okLine() : tone==Tone.BAD ? p.badLine() : p.border()); g.draw(shape);
            int left=large ? 12 : 8;
            g.setColor(tone==Tone.GOOD ? p.okDot() : tone==Tone.BAD ? p.badDot() : p.muted());
            g.fill(new Ellipse2D.Float(left,(getHeight()-7)/2f,7,7));
            g.setFont(face()); FontMetrics metrics=g.getFontMetrics();
            g.setColor(tone==Tone.GOOD ? p.ok() : tone==Tone.BAD ? p.bad() : p.text());
            g.drawString(text,left+13,(getHeight()-metrics.getHeight())/2+metrics.getAscent()); g.dispose();
        }
    }
    /** A caption above a large value and its unit. */
    static final class Figure extends JPanel {
        private final Text value=text("\u2013",8,Font.BOLD),unit=muted("",-1);
        Figure(String caption,String tip) {
            super(new BorderLayout(0,2)); setOpaque(false); setToolTipText(tip);
            JPanel line=clear(new BorderLayout(6,0));
            unit.setVerticalAlignment(SwingConstants.BOTTOM); unit.setBorder(pad(0,0,3,0));
            line.add(value,BorderLayout.WEST); line.add(unit,BorderLayout.CENTER);
            add(muted(caption,-1),BorderLayout.NORTH); add(line,BorderLayout.CENTER);
        }
        void show(String value,String unit) { this.value.setText(value); this.unit.setText(unit); }
    }
    /** Coloured squares and names for the wait classes on show. */
    static final class Legend extends JComponent {
        private static final int SWATCH=16,GAP=14;
        private final boolean trailing;
        private List<String> names=List.of();
        /** Runs on to more lines when there isn't room for one; trailing lines it up on the right. */
        Legend(boolean trailing) { this.trailing=trailing; setFont(font(-1,Font.PLAIN)); }
        void show(Collection<String> classes) {
            List<String> ordered=new ArrayList<>();
            for(String name:Theme.now().waits().keySet()) if(classes.contains(name)) ordered.add(name);
            if(ordered.equals(names)) return;
            names=ordered; revalidate(); repaint();
        }
        private static int width(List<String> line,FontMetrics metrics) { int width=0; for(String name:line) width+=SWATCH+metrics.stringWidth(name)+GAP; return Math.max(0,width-GAP); }
        List<List<String>> lines(int room) {
            FontMetrics metrics=getFontMetrics(font(-1,Font.PLAIN)); List<List<String>> lines=new ArrayList<>(); List<String> line=new ArrayList<>();
            for(String name:names) {
                line.add(name);
                if(line.size()>1 && width(line,metrics)>room) { line.remove(line.size()-1); lines.add(line); line=new ArrayList<>(List.of(name)); }
            }
            lines.add(line); return lines;
        }
        @Override public void setBounds(int x,int y,int width,int height) {
            boolean changed=width!=getWidth(); super.setBounds(x,y,width,height);
            if(changed) SwingUtilities.invokeLater(this::revalidate); // The number of lines depends on the width.
        }
        @Override public Dimension getPreferredSize() {
            FontMetrics m=getFontMetrics(font(-1,Font.PLAIN)); int lines=getWidth()==0 ? 1 : lines(getWidth()).size();
            return new Dimension(width(names,m),lines*m.getHeight()+(lines-1)*5);
        }
        @Override public Dimension getMinimumSize() { return new Dimension(0,getPreferredSize().height); }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g=smooth(graphics); g.setFont(font(-1,Font.PLAIN)); FontMetrics m=g.getFontMetrics();
            int base=(getHeight()-getPreferredSize().height)/2+m.getAscent();
            for(List<String> line:lines(getWidth())) {
                int x=trailing ? getWidth()-width(line,m) : 0;
                for(String name:line) {
                    g.setColor(Theme.wait(name)); g.fill(new RoundRectangle2D.Float(x,base-9,10,10,4,4));
                    g.setColor(Theme.now().muted()); g.drawString(name,x+SWATCH,base);
                    x+=SWATCH+m.stringWidth(name)+GAP;
                }
                base+=m.getHeight()+5;
            }
            g.dispose();
        }
    }

    // -- Controls -------------------------------------------------------------

    enum Kind { PRIMARY, DANGER, PLAIN, TOOL, LINK, REMOVE }
    static final class Button extends JButton {
        private Kind kind;
        Button(String text,Icon icon,Kind kind,Runnable action) {
            super(text,icon); this.kind=kind;
            setIconTextGap(7); setRolloverEnabled(true);
            if(action!=null) addActionListener(event->action.run());
            style();
        }
        void setKind(Kind kind) { this.kind=kind; style(); repaint(); }
        private boolean filled() { return kind==Kind.PRIMARY || kind==Kind.DANGER; }
        private void style() {
            setContentAreaFilled(false); setOpaque(false); setBorderPainted(false); setFocusPainted(false);
            boolean strong=filled() || kind==Kind.LINK;
            setFont(font(0,strong ? Font.BOLD : Font.PLAIN));
            setBorder(filled() || kind==Kind.PLAIN ? pad(7,16,7,16) : pad(7,8,7,8));
        }
        @Override public void updateUI() { setUI(new BasicButtonUI()); if(kind!=null) style(); }
        @Override public Color getForeground() {
            if(kind==null) return super.getForeground();
            if(!isEnabled()) return filled() ? new Color(255,255,255,190) : Theme.now().muted();
            return switch(kind) { case PRIMARY,DANGER -> Color.WHITE; case LINK -> Theme.now().accent(); case REMOVE -> Theme.now().bad(); default -> Theme.now().text(); };
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g=smooth(graphics); Shape shape=new RoundRectangle2D.Float(.5f,.5f,getWidth()-1f,getHeight()-1f,8,8);
            boolean hover=isEnabled() && getModel().isRollover(),down=getModel().isArmed() && getModel().isPressed();
            if(filled()) {
                Color fill=kind==Kind.PRIMARY ? Theme.PRIMARY : Theme.DANGER;
                if(!isEnabled()) fill=new Color(fill.getRed(),fill.getGreen(),fill.getBlue(),120);
                else if(down || hover) fill=new Color((int)(fill.getRed()*.88),(int)(fill.getGreen()*.88),(int)(fill.getBlue()*.88));
                g.setColor(fill); g.fill(shape);
            } else {
                if(kind==Kind.PLAIN) { g.setColor(Theme.now().field()); g.fill(shape); }
                if(hover || down) { g.setColor(Theme.now().track()); g.fill(shape); }
                if(kind==Kind.PLAIN) { g.setColor(Theme.now().border()); g.draw(shape); }
            }
            if(isFocusOwner()) {
                g.setColor(filled() ? Color.WHITE : Theme.now().accent()); g.setStroke(new BasicStroke(1.5f));
                g.draw(new RoundRectangle2D.Float(2.5f,2.5f,getWidth()-5f,getHeight()-5f,6,6));
            }
            g.dispose(); super.paintComponent(graphics);
        }
    }
    /** A choice of a few values, side by side. Arrow keys move between them. */
    static final class Segments<T> extends JPanel {
        private final Map<T,JToggleButton> buttons=new LinkedHashMap<>();
        Segments(List<T> values,Function<T,String> name,T selected,Consumer<T> changed) {
            super(new GridLayout(1,0)); setOpaque(false); setBorder(pad(3,3,3,3));
            ButtonGroup group=new ButtonGroup();
            for(T value:values) {
                JToggleButton button=new Segment(name.apply(value));
                button.setSelected(value.equals(selected)); group.add(button); buttons.put(value,button); add(button);
                button.addActionListener(event->changed.accept(value));
            }
            List<JToggleButton> all=new ArrayList<>(buttons.values());
            for(int i=0;i<all.size();i++) {
                arrow(all.get(i),"LEFT",i==0 ? null : all.get(i-1)); arrow(all.get(i),"RIGHT",i==all.size()-1 ? null : all.get(i+1));
            }
        }
        private static void arrow(JToggleButton from,String key,JToggleButton to) {
            from.getInputMap().put(KeyStroke.getKeyStroke(key),key);
            from.getActionMap().put(key,new AbstractAction() {
                @Override public void actionPerformed(java.awt.event.ActionEvent event) { if(to!=null) { to.requestFocusInWindow(); to.doClick(0); } }
            });
        }
        T selected() { for(Map.Entry<T,JToggleButton> entry:buttons.entrySet()) if(entry.getValue().isSelected()) return entry.getKey(); return null; }
        void select(T value) { buttons.get(value).setSelected(true); }
        JToggleButton button(T value) { return buttons.get(value); }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g=smooth(graphics); g.setColor(Theme.now().track());
            g.fill(new RoundRectangle2D.Float(0,0,getWidth(),getHeight(),12,12)); g.dispose();
        }
    }
    private static final class Segment extends JToggleButton {
        Segment(String text) { super(text); setRolloverEnabled(true); }
        @Override public void updateUI() {
            setUI(new BasicToggleButtonUI()); setContentAreaFilled(false); setOpaque(false); setFocusPainted(false); setBorder(pad(7,12,7,12));
        }
        @Override public Font getFont() { return font(-1,isSelected() ? Font.BOLD : Font.PLAIN); }
        @Override public Dimension getPreferredSize() {
            FontMetrics metrics=getFontMetrics(font(-1,Font.BOLD)); // Sized for bold, so choosing one never moves the others.
            return new Dimension(metrics.stringWidth(getText())+24,30);
        }
        @Override public Color getForeground() { return isSelected() ? Theme.now().text() : Theme.now().muted(); }
        @Override protected void paintComponent(Graphics graphics) {
            if(isSelected()) {
                Graphics2D g=smooth(graphics); Shape shape=new RoundRectangle2D.Float(.5f,.5f,getWidth()-1f,getHeight()-1f,8,8);
                g.setColor(Theme.now().field()); g.fill(shape);
                g.setColor(Theme.now().accent()); g.setStroke(new BasicStroke(isFocusOwner() ? 2f : 1f)); g.draw(shape); g.dispose();
            }
            super.paintComponent(graphics);
        }
    }
    static final class Switch extends JToggleButton {
        Switch(String name,boolean on,Consumer<Boolean> changed) {
            setSelected(on); getAccessibleContext().setAccessibleName(name);
            Dimension size=new Dimension(46,28); setPreferredSize(size); setMinimumSize(size); setMaximumSize(size);
            addActionListener(event->changed.accept(isSelected()));
        }
        @Override public void updateUI() { setUI(new BasicToggleButtonUI()); setContentAreaFilled(false); setOpaque(false); setBorder(pad(0,0,0,0)); }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g=smooth(graphics);
            g.setColor(isSelected() ? Theme.PRIMARY : Theme.now().muted()); g.fill(new RoundRectangle2D.Float(2,2,42,24,24,24));
            g.setColor(Color.WHITE); g.fill(new Ellipse2D.Float(isSelected() ? 23 : 5,5,18,18));
            if(isFocusOwner()) { g.setColor(Theme.now().accent()); g.draw(new RoundRectangle2D.Float(.5f,.5f,45,27,27,27)); }
            g.dispose();
        }
    }
    /** Underlined tabs, as across the top of the SwingBench run view. */
    static final class Tab extends JToggleButton {
        Tab(String text) { super(text); }
        @Override public void updateUI() { setUI(new BasicToggleButtonUI()); setContentAreaFilled(false); setOpaque(false); setFocusPainted(false); setBorder(pad(12,14,12,14)); }
        @Override public Font getFont() { return font(0,Font.PLAIN); }
        @Override public Color getForeground() { return isSelected() ? Theme.now().text() : Theme.now().muted(); }
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g=smooth(graphics); g.setColor(Theme.now().accent());
            if(isSelected()) g.fillRect(0,getHeight()-3,getWidth(),3);
            if(isFocusOwner()) g.draw(new RoundRectangle2D.Float(4.5f,5.5f,getWidth()-9f,getHeight()-13f,6,6));
            g.dispose();
        }
    }

    // -- Icons ----------------------------------------------------------------

    enum Shape16 { SLIDERS, SUN, MOON, SHRINK, GROW, PLUS, EDIT, REMOVE, COPY, RECORD, STOP }
    /** Drawn on a 16-unit grid in the colour of the component they sit on. */
    record Glyph(Shape16 shape) implements Icon {
        public int getIconWidth() { return 16; }
        public int getIconHeight() { return 16; }
        public void paintIcon(Component owner,Graphics graphics,int x,int y) {
            Graphics2D g=smooth(graphics); g.translate(x,y); g.setColor(owner.getForeground());
            g.setStroke(new BasicStroke(1.5f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            switch(shape) {
                case SLIDERS -> { lines(g,2,4,9,4, 13,4,14,4, 2,12,3,12, 7,12,14,12); g.draw(new Ellipse2D.Float(9,2,4,4)); g.draw(new Ellipse2D.Float(3,10,4,4)); }
                case SUN -> { g.draw(new Ellipse2D.Float(5,5,6,6)); lines(g,8,1,8,2.5, 8,13.5,8,15, 1,8,2.5,8, 13.5,8,15,8, 3,3,4,4, 12,12,13,13, 13,3,12,4, 4,12,3,13); }
                case MOON -> { Area moon=new Area(new Ellipse2D.Float(2,2,12,12)); moon.subtract(new Area(new Ellipse2D.Float(6.5f,.5f,10,10))); g.draw(moon); }
                case SHRINK -> { g.draw(new RoundRectangle2D.Float(1.5f,2.5f,13,11,3,3)); g.fill(new RoundRectangle2D.Float(8,8,5,4,1,1)); }
                case GROW -> { g.draw(new RoundRectangle2D.Float(1.5f,2.5f,13,11,3,3)); lines(g,5,10,11,6, 11,6,7.5,6, 11,6,11,9.5); }
                case PLUS -> lines(g,8,3,8,13, 3,8,13,8);
                case EDIT -> { Path2D pen=new Path2D.Float(); pen.moveTo(3,13); pen.lineTo(3.6,10); pen.lineTo(11,2.6); pen.lineTo(13.4,5); pen.lineTo(6,12.4); pen.closePath(); g.draw(pen); }
                case REMOVE -> { lines(g,2.5,4,13.5,4, 6,4,6.5,2, 6.5,2,9.5,2, 9.5,2,10,4, 4,4,4.7,14, 4.7,14,11.3,14, 11.3,14,12,4, 8,7,8,11); }
                case COPY -> { g.draw(new RoundRectangle2D.Float(5.5f,5.5f,8,8,2,2)); lines(g,10.5,2.5,2.5,2.5, 2.5,2.5,2.5,10.5); }
                case RECORD -> g.fill(new Ellipse2D.Float(3.5f,3.5f,9,9));
                case STOP -> g.fill(new Rectangle2D.Float(3.5f,3.5f,9,9));
            }
            g.dispose();
        }
        private static void lines(Graphics2D g,double... p) { for(int i=0;i<p.length;i+=4) g.draw(new Line2D.Double(p[i],p[i+1],p[i+2],p[i+3])); }
    }
    /** The product's mark: a load chart on the SwingBench tools' blue tile. */
    record Mark(int size) implements Icon {
        public int getIconWidth() { return size; }
        public int getIconHeight() { return size; }
        public void paintIcon(Component owner,Graphics graphics,int x,int y) {
            Graphics2D g=smooth(graphics); g.translate(x,y); g.scale(size/28d,size/28d);
            g.setColor(Theme.PRIMARY); g.fill(new RoundRectangle2D.Float(0,0,28,28,12,12));
            Path2D area=new Path2D.Double(); double[] a={5,21, 5,17, 9,14, 13,16, 18,8, 23,14, 23,21};
            area.moveTo(a[0],a[1]); for(int i=2;i<a.length;i+=2) area.lineTo(a[i],a[i+1]); area.closePath();
            g.setColor(Color.WHITE); g.fill(area);
            Path2D line=new Path2D.Double(); line.moveTo(5,12.5); line.lineTo(9,9.5); line.lineTo(13,11.5); line.lineTo(17,5.5);
            g.setColor(new Color(255,255,255,150)); g.setStroke(new BasicStroke(1.8f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND)); g.draw(line); g.dispose();
        }
        static List<Image> images() {
            List<Image> images=new ArrayList<>();
            for(int size:new int[]{16,32,64,128,256}) {
                java.awt.image.BufferedImage image=new java.awt.image.BufferedImage(size,size,java.awt.image.BufferedImage.TYPE_INT_ARGB);
                Graphics g=image.createGraphics(); new Mark(size).paintIcon(null,g,0,0); g.dispose(); images.add(image);
            }
            return images;
        }
    }
}
