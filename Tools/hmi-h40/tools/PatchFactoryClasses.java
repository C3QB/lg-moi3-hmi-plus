import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.zip.ZipFile;
import jdk.internal.org.objectweb.asm.ClassReader;
import jdk.internal.org.objectweb.asm.ClassVisitor;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/**
 * Derives the H40 supplier overrides from the user's own main JAR and stops if the code is not as expected.
 * Usage: PatchFactoryClasses MAIN.jar SETTINGS_CLASSES AREA_CLASSES
 */
public final class PatchFactoryClasses implements Opcodes {
    private static final String SETTINGS="moi3/performance/SettingsHook",AREA="moi3/aaarea/AndroidAutoArea";
    private static final String HANDLER="Lde/vw/mib/viewmanager/internal/ViewHandler;";
    private static final String CLONES="Lde/vw/mib/widgets/interfaces/WidgetCloneFactory;";
    private static final String VIEWS="de/vw/mib/view/internal/LocalViewHandlerFactory";
    private static final String NODES="de/vw/mib/view/internal/tree/AbstractNodeController";
    private static final String SKIN="de/vw/mib/skin/internal/AbstractSkinDatapoolUpdater";
    private static final String CANVAS="generated/de/vw/mib/appui/smartphoneintegration/internal/AppScriptWidget";
    private interface Hook {MethodVisitor create(MethodVisitor next);}
    private static int placed;

    public static void main(String[] args)throws Exception {
        Path settings=Paths.get(args[1]),area=Paths.get(args[2]);
        try(ZipFile jar=new ZipFile(args[0])) {
            patch(jar,settings,VIEWS,"createViewHandler","(Ljava/lang/String;)"+HANDLER,1,ViewResult::new);
            patch(jar,settings,NODES,null,"(Lde/vw/mib/view/internal/tree/CloneData;"+CLONES+")V",1,CloneArgument::new);
            patch(jar,area,SKIN,"setLocalSkinInt","(II)V",1,SkinValue::new);
            patch(jar,area,CANVAS,"evalAndroidautoMainSwitchDimensionBehavior","()V",2,CanvasValue::new);
        }
    }

    private static void patch(ZipFile jar,Path out,String name,String method,String type,int expected,Hook hook)throws Exception {
        byte[] original;
        try(InputStream in=jar.getInputStream(jar.getEntry(name+".class"))) {original=in.readAllBytes();}
        placed=0;
        ClassReader reader=new ClassReader(original);
        ClassWriter writer=new ClassWriter(reader,0);
        reader.accept(new ClassVisitor(ASM5,writer) {
            @Override public MethodVisitor visitMethod(int access,String found,String signature,String generic,String[] errors) {
                MethodVisitor next=super.visitMethod(access,found,signature,generic,errors);
                boolean code=(access&(ACC_ABSTRACT|ACC_NATIVE))==0;
                boolean match=signature.equals(type)&&(method==null?(access&ACC_STATIC)==0:found.equals(method));
                return code&&match?hook.create(next):next;
            }
        },0);
        if(placed!=expected)throw new IllegalStateException(name+": expected "+expected+" hooks, placed "+placed);
        Path target=out.resolve(name+".class");
        Files.createDirectories(target.getParent());
        Files.write(target,writer.toByteArray());
    }

    /** return handler -> return SettingsHook.wrap(handler, viewPackage, viewName) */
    private static final class ViewResult extends MethodVisitor {
        ViewResult(MethodVisitor next){super(ASM5,next);}
        @Override public void visitInsn(int opcode) {
            if(opcode==ARETURN) {
                super.visitVarInsn(ALOAD,0);
                super.visitFieldInsn(GETFIELD,VIEWS,"localViewPackage","Ljava/lang/String;");
                super.visitVarInsn(ALOAD,1);
                super.visitMethodInsn(INVOKESTATIC,SETTINGS,"wrap","("+HANDLER+"Ljava/lang/String;Ljava/lang/String;)"+HANDLER,false);
                placed++;
            }
            super.visitInsn(opcode);
        }
        @Override public void visitMaxs(int stack,int locals){super.visitMaxs(stack+2,locals);}
    }

    /** factory = SettingsHook.cloneFactory(factory), at the start */
    private static final class CloneArgument extends MethodVisitor {
        CloneArgument(MethodVisitor next){super(ASM5,next);}
        @Override public void visitCode() {
            super.visitCode();
            super.visitVarInsn(ALOAD,2);
            super.visitMethodInsn(INVOKESTATIC,SETTINGS,"cloneFactory","("+CLONES+")"+CLONES,false);
            super.visitVarInsn(ASTORE,2);
            placed++;
        }
        @Override public void visitMaxs(int stack,int locals){super.visitMaxs(Math.max(stack,1),locals);}
    }

    /** value -> AndroidAutoArea.skinInt(id, value) */
    private static final class SkinValue extends MethodVisitor {
        SkinValue(MethodVisitor next){super(ASM5,next);}
        @Override public void visitVarInsn(int opcode,int variable) {
            if(opcode!=ILOAD||variable!=2){super.visitVarInsn(opcode,variable);return;}
            super.visitVarInsn(ILOAD,1);
            super.visitVarInsn(ILOAD,2);
            super.visitMethodInsn(INVOKESTATIC,AREA,"skinInt","(II)I",false);
            placed++;
        }
        @Override public void visitMaxs(int stack,int locals){super.visitMaxs(stack+1,locals);}
    }

    /** inInt(5) is the full-screen height and inInt(8) its y position */
    private static final class CanvasValue extends MethodVisitor {
        private int index=-1;
        CanvasValue(MethodVisitor next){super(ASM5,next);}
        @Override public void visitInsn(int opcode){index=opcode>=ICONST_0&&opcode<=ICONST_5?opcode-ICONST_0:-1;super.visitInsn(opcode);}
        @Override public void visitIntInsn(int opcode,int value){index=opcode==BIPUSH?value:-1;super.visitIntInsn(opcode,value);}
        @Override public void visitMethodInsn(int opcode,String owner,String name,String type,boolean itf) {
            super.visitMethodInsn(opcode,owner,name,type,itf);
            if(name.equals("inInt")&&(index==5||index==8)) {
                super.visitMethodInsn(INVOKESTATIC,AREA,index==5?"canvasHeight":"canvasY","(I)I",false);
                placed++;
            }
            index=-1;
        }
    }
}
