package moi3.performance;

/** Rows for the optional aa-area module: Android Auto in the full display area, and the density that it announces to the phone. */
final class AndroidAutoAreaSettings {
    static final int KIND=138,DPI=137;
    /** 120 to 240 in steps of 5, and the 203 of the factory. */
    private static final int[] DENSITIES=densities();
    private AndroidAutoAreaSettings(){}
    private static int[] densities(){
        int[] result=new int[26];
        for(int i=0,value=120;i<result.length;i++){
            if(i==17){result[i]=203;continue;}
            result[i]=value;value+=5;
        }
        return result;
    }
    static boolean owns(int kind){return kind==KIND||kind==DPI;}
    static int count(){return DENSITIES.length;}
    static String option(int index){return DENSITIES[index]+" dpi";}
    /** The nearest one in the list. */
    static int selected(){
        int dpi=203,result=0;
        try{dpi=(Integer)module().getMethod("dpi").invoke(null);}
        catch(ReflectiveOperationException|LinkageError absent){System.err.println("[AA AREA] "+absent);}
        for(int i=1;i<DENSITIES.length;i++)if(Math.abs(DENSITIES[i]-dpi)<Math.abs(DENSITIES[result]-dpi))result=i;
        return result;
    }
    static boolean selectDpi(int index){
        try{module().getMethod("setDpi",int.class).invoke(null,DENSITIES[index]);return true;}
        catch(ReflectiveOperationException|LinkageError failure){System.err.println("[AA AREA] "+failure);return false;}
    }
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
