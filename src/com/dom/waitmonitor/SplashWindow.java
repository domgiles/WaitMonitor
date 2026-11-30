package com.dom.waitmonitor;


import java.awt.Color;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.Font;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.MediaTracker;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.font.FontRenderContext;


public class SplashWindow extends Window implements ConnectionListener {

    private Image splashImage;
    private int percentageConnected = 0;
    private String hostBeingConnectedTo = "";

    private boolean paintCalled = false;

    public SplashWindow(Frame owner, Image splashImage) {
        super(owner);
        this.splashImage = splashImage;

        MediaTracker mt = new MediaTracker(this);
        mt.addImage(splashImage, 0);

        try {
            mt.waitForID(0);
        } catch (InterruptedException ie) {
        }

        int imgWidth = splashImage.getWidth(this);
        int imgHeight = splashImage.getHeight(this);
        setSize(imgWidth, imgHeight);

        Dimension screenDim = Toolkit.getDefaultToolkit().getScreenSize();
        setLocation((screenDim.width - imgWidth) / 2, (screenDim.height - imgHeight) / 2);

        MouseAdapter disposeOnClick = new MouseAdapter() {

            public void mouseClicked(MouseEvent evt) {
                synchronized (SplashWindow.this) {
                    SplashWindow.this.paintCalled = true;
                    SplashWindow.this.notifyAll();
                }

                dispose();
            }

        };

        addMouseListener(disposeOnClick);
    }

    public void update(Graphics g) {
        g.setColor(getForeground());
        paint(g);

    }

    public void connectionEventOccured(int percentageConnected) {
        this.percentageConnected = percentageConnected;
        repaint();
    }

    public void connectingToEventOccured(String hostname) {
        this.hostBeingConnectedTo = hostname;
        repaint();
    }

    public void paint(Graphics g) {
        g.drawImage(splashImage, 0, 0, this);
        Graphics2D g2 = (Graphics2D)g;
        Font font = new Font("Arial", Font.PLAIN, 9);
        g2.setColor(Color.black);
        FontRenderContext frc = g2.getFontRenderContext();
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setFont(font);
        g2.setColor(Color.black);
        g2.drawString("Connecting to Host : " + hostBeingConnectedTo, 14, 125);
        g2.drawString("Servers Connected : " + percentageConnected + "%", 14, 140);

        if (!paintCalled) {
            paintCalled = true;

            synchronized (this) {
                notifyAll();
            }
        }
    }

    public void display() {
        this.toFront();
        this.setVisible(true);

        if (!EventQueue.isDispatchThread()) {
            synchronized (this) {
                while (!this.paintCalled) {
                    try {
                        this.wait();
                    } catch (InterruptedException e) {
                    }
                }
            }
        }
    }

    public static Frame splash(Image splashImage) {
        Frame f = new Frame();
        SplashWindow w = new SplashWindow(f, splashImage);

        w.toFront();
        w.setVisible(true);

        if (!EventQueue.isDispatchThread()) {
            synchronized (w) {
                while (!w.paintCalled) {
                    try {
                        w.wait();
                    } catch (InterruptedException e) {
                    }
                }
            }
        }

        return f;
    }

}
