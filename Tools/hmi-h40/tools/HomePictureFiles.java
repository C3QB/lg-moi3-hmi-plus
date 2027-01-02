package moi3.performance;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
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
                BufferedImage picture=centered(read(runtime,IN+"dial-faces/"+face.id+".png"),face);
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
        g.setPaint(new GradientPaint(0,0,new Color(0x1E2638),0,100,new Color(0x070A12)));
        g.fill(new RoundRectangle2D.Double(0,0,100,100,62,62));
        // A thin edge, because the bar is as dark as the icon.
        g.setStroke(new BasicStroke(1.6f));
        g.setColor(new Color(0x46506A));
        g.draw(new RoundRectangle2D.Double(.8,.8,98.4,98.4,61,61));
        // The HMI+ logo of the project: wide letters, a raised plus and a line. Drawn, so that the build does not need a font.
        g.setColor(Color.WHITE);
        for(double[] box:new double[][]{{9,38,6.6,26},{24,38,6.6,26},{15,48,9.5,6},{35.5,38,6.6,26},{55,38,6.6,26},{66.5,38,6.6,26}})g.fill(new Rectangle2D.Double(box[0],box[1],box[2],box[3]));
        Path2D middle=path(new double[]{35.5,38,43,38,48.55,49.5,54.1,38,61.6,38,51.2,59,45.9,59});
        middle.closePath();
        g.fill(middle);
        g.setColor(new Color(0xEE6C35));
        g.fill(new Rectangle2D.Double(76.5,37.2,15,4.6));
        g.fill(new Rectangle2D.Double(81.7,32,4.6,15));
        g.fill(new Rectangle2D.Double(9,72,82.5,2.6));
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
    /** Some faces are a little above the middle of their picture, and the scale and pointer are in the middle. */
    private static BufferedImage centered(BufferedImage picture,DialFace face){
        double up=face==DialFace.MIB2P||face==DialFace.VW_2?.009:face==DialFace.VW?.0065:0;
        if(up==0)return picture;
        BufferedImage result=new BufferedImage(picture.getWidth(),picture.getHeight(),BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=result.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(picture,java.awt.geom.AffineTransform.getTranslateInstance(0,up*picture.getHeight()),null);
        g.dispose();
        return result;
    }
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
