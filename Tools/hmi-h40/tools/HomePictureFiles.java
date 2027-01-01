package moi3.performance;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;

/**
 * Draws the HMI+ icons, and makes the dial faces and tile pictures of the H40 home screen from the ones in an HMI+ tile runtime: faces
 * in the sizes of HomeDials, tiles in the shapes of HomeTileBackground. Usage: HomePictureFiles OUT [tile-runtime.jar]
 */
public final class HomePictureFiles {
    private static final String IN="moi3/performance/";
    private static final int HEIGHT=470;

    public static void main(String[] args)throws Exception {
        File out=new File(args[0]);
        // The factory has its icons in these places: the whole picture in the main menu, and above a reflection in the bar.
        BufferedImage menu=new BufferedImage(107,107,BufferedImage.TYPE_INT_ARGB),bar=new BufferedImage(162,104,BufferedImage.TYPE_INT_ARGB);
        icon(menu,0,0,107);
        icon(bar,46,17,72);
        for(int y=89;y<104;y++)for(int x=46;x<118;x++){
            int pixel=bar.getRGB(x,177-y);
            bar.setRGB(x,y,Math.round((pixel>>>24)*.3f*(104-y)/15f)<<24|pixel&0xFFFFFF);
        }
        write(out,"icon-menu",menu);
        write(out,"icon-bar",bar);
        if(args.length<2)return;
        HomeTileShape.use();
        try(ZipFile runtime=new ZipFile(args[1])){
            for(DialFace face:DialFace.values()){
                if(face==DialFace.BLANK||face.vectorFill())continue;
                BufferedImage picture=read(runtime,IN+"dial-faces/"+face.id+".png");
                for(int size:HomeDials.SIZES)write(out,HomePictures.face(face,size),scale(picture,size));
            }
            for(int picture=1;picture<HomeTileBackground.PICTURES.length;picture++){
                BufferedImage texture=read(runtime,IN+"backgrounds/"+HomeTileBackground.PICTURES[picture]+"-3.png");
                for(int shape=0;shape<4;shape++){
                    boolean last=shape==3;
                    int display=3+Math.min(shape,2);
                    write(out,HomeTileBackground.name(picture,display,last),tile(texture,display,last));
                }
            }
        }
    }
    private static void icon(BufferedImage picture,int x,int y,int size){
        Graphics2D g=picture.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE);
        g.translate(x,y);
        g.scale(size/100.,size/100.);
        g.setPaint(new GradientPaint(0,0,new Color(0x5B6678),0,100,new Color(0x12161E)));
        g.fill(new RoundRectangle2D.Double(0,0,100,100,62,62));
        g.setStroke(new BasicStroke(6.5f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g.setColor(Color.WHITE);
        // Three sliders and a plus: the settings of HMI+.
        int[] knobs={62,36,46};
        for(int i=0;i<3;i++){
            int line=30+i*20,end=i==2?60:78;
            g.setColor(Color.WHITE);
            g.draw(path(new double[]{22,line,end,line}));
            g.setColor(new Color(0xFF7A1A));
            g.fill(new java.awt.geom.Ellipse2D.Double(knobs[i]-7.5,line-7.5,15,15));
        }
        g.draw(path(new double[]{70,70,84,70}));
        g.draw(path(new double[]{77,63,77,77}));
        g.dispose();
    }
    private static Path2D path(double[] points){
        Path2D path=new Path2D.Double();
        path.moveTo(points[0],points[1]);
        for(int i=2;i<points.length;i+=2)path.lineTo(points[i],points[i+1]);
        return path;
    }
    private static BufferedImage read(ZipFile jar,String name)throws Exception {
        ZipEntry entry=jar.getEntry(name);
        if(entry==null)throw new IllegalStateException("The HMI+ package has no "+name);
        try(InputStream in=jar.getInputStream(entry)){return ImageIO.read(in);}
    }
    private static void write(File out,String name,BufferedImage picture)throws Exception {ImageIO.write(picture,"png",new File(out,name+".png"));}
    /** In halves, so no pixel of the large picture is skipped. */
    private static BufferedImage scale(BufferedImage picture,int size){
        while(picture.getWidth()>size*2)picture=draw(picture,picture.getWidth()/2);
        BufferedImage result=draw(picture,size),plain=new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<size;y++)for(int x=0;x<size;x++)plain.setRGB(x,y,result.getRGB(x,y));
        return plain;
    }
    private static BufferedImage draw(BufferedImage picture,int size){
        BufferedImage result=new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g=result.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(picture,0,0,size,size,null);
        g.dispose();
        return result;
    }
    /** The texture follows the left edge; the light edges of its own shape stay outside. */
    private static BufferedImage tile(BufferedImage texture,int display,boolean last){
        BufferedImage result=new BufferedImage(HomeTileBackground.WIDTH,HEIGHT,BufferedImage.TYPE_INT_ARGB);
        float scale=(texture.getHeight()-12f)/HEIGHT;
        for(int y=0;y<HEIGHT;y++){
            int from=Math.round(6+y*scale),start=0;
            while(texture.getRGB(start,from)>>>24<255)start++;
            for(int x=0;x<result.getWidth();x++){
                int cover=Math.round(255*HomeTileBackground.cover(display,HEIGHT,last,x,y));
                if(cover==0)continue;
                int at=Math.round(start+5+Math.max(0,x-HomeTileBackground.left(display,y))*scale);
                while(at>=texture.getWidth()-5||texture.getRGB(Math.min(texture.getWidth()-1,at+4),from)>>>24<255)at--;
                result.setRGB(x,y,cover<<24|texture.getRGB(at,from)&0xFFFFFF);
            }
        }
        return result;
    }
}
