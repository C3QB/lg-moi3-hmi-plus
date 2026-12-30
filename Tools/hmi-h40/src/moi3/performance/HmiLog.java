package moi3.performance;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.regex.Pattern;

/** Keeps the HMI+ messages of this start and the one before in a small file, because the unit drops the output of the HMI. */
public final class HmiLog {
    private static final Pattern OWN=Pattern.compile("\\[[A-Z][A-Z0-9 +]*\\] .*",Pattern.DOTALL);
    private static final int LIMIT=48*1024;
    private static Path file;
    private static int size;
    private static PrintStream mine;
    private static int attached;
    private HmiLog(){}
    public static synchronized void install(){
        if(file!=null)return;
        String path=System.getProperty("moi3.log.file",Boolean.getBoolean("moi3.oncar")?"/vw/moi3-hmi-trial/hmiplus.log":"");
        if(path.isEmpty())return;
        file=Paths.get(path);
        try{
            if(Files.exists(file))Files.move(file,file.resolveSibling(file.getFileName()+".1"),StandardCopyOption.REPLACE_EXISTING);
        }catch(IOException|RuntimeException failure){size=LIMIT;return;}
        attach();
    }
    /** The HMI can set its own error stream after this class did; then follow that one. Called once per second. */
    public static synchronized void attach(){
        if(file==null||System.err==mine||attached>=5)return;
        attached++;
        System.setErr(mine=new PrintStream(System.err,true){
            @Override public void println(String line){super.println(line);if(line!=null&&OWN.matcher(line).matches())keep(line);}
        });
    }
    private static synchronized void keep(String line){
        if(size>=LIMIT)return;
        byte[] bytes=(System.nanoTime()/1000000000L+" "+line+"\n").getBytes(StandardCharsets.UTF_8);
        size+=bytes.length;
        try{Files.write(file,bytes,StandardOpenOption.CREATE,StandardOpenOption.APPEND);}
        catch(IOException|RuntimeException failure){size=LIMIT;}
    }
}
