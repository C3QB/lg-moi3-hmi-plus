package moi3.performance;

/** Row for the optional aa-area module: Android Auto in the full display area. */
final class AndroidAutoAreaSettings {
    static final int KIND=138;
    private AndroidAutoAreaSettings(){}
    private static Class<?> module()throws ClassNotFoundException{return Class.forName("moi3.aaarea.AndroidAutoArea");}
    static boolean available(){
        try{module();return true;}
        catch(ClassNotFoundException|LinkageError absent){return false;}
    }
    static boolean checked(){
        try{return (Boolean)module().getMethod("enabled").invoke(null);}
        catch(ReflectiveOperationException|LinkageError absent){return false;}
    }
    static boolean select(boolean value){
        try{module().getMethod("setEnabled",boolean.class).invoke(null,value);return true;}
        catch(ReflectiveOperationException|LinkageError failure){System.err.println("[AA AREA] "+failure);return false;}
    }
}
