package com.pixeltouch.app;

import android.os.IBinder;
import android.os.Parcel;
import java.lang.reflect.Method;

/** Runs only inside Shizuku's shell UserService. Based on the actual
 * DirectBinderInjector and ReflectionInjector in PixelTrigger classes4.dex.
 * One vendor slot; never switch backend during an uncertain hold.
 */
final class NubiaInjector {
    private final IBinder input;
    private final Object manager;
    private final Method reflection;
    private boolean held,uncertain;
    private int x,y;
    NubiaInjector() throws Exception {
        if(android.os.Process.myUid()!=2000)throw new IllegalStateException("Expected shell UID 2000");
        IBinder b=null;Object m=null;Method method=null;
        try{
            Class<?> sm=Class.forName("android.os.ServiceManager");
            Method get=sm.getDeclaredMethod("getService",String.class);get.setAccessible(true);
            IBinder candidate=(IBinder)get.invoke(null,"input");
            if(candidate!=null&&"android.hardware.input.IInputManager".equals(candidate.getInterfaceDescriptor()))b=candidate;
        }catch(Exception ignored){}
        if(b==null){
            Class<?> im=Class.forName("android.hardware.input.InputManager");
            Method instance=im.getDeclaredMethod("getInstance");instance.setAccessible(true);m=instance.invoke(null);
            method=im.getDeclaredMethod("virtualTouchEvent",int.class,int.class,int.class,int.class,int.class,int.class);method.setAccessible(true);
            if(m==null)throw new IllegalStateException("Nubia InputManager unavailable");
        }
        input=b;manager=m;reflection=method;
    }
    String kind(){return input!=null?"DirectBinderInjector":"ReflectionInjector";}
    private void send(int action,int x,int y) throws Exception {
        if(input==null){reflection.invoke(manager,-4,action,1,-2,x,y);return;}
        Parcel p=Parcel.obtain(),r=Parcel.obtain();
        try{
            p.writeInterfaceToken("android.hardware.input.IInputManager");
            p.writeInt(-4);p.writeInt(action);p.writeInt(1);p.writeInt(-2);p.writeInt(x);p.writeInt(y);
            if(!input.transact(126,p,r,0))throw new UnsupportedOperationException("IInputManager transaction 126 not handled");
            r.readException();
        }finally{r.recycle();p.recycle();}
    }
    synchronized void down(int px,int py)throws Exception{
        if(held||uncertain)throw new IllegalStateException("Vendor slot busy or uncertain");
        x=px;y=py;held=true;
        try{send(0,x,y);}catch(Exception e){uncertain=true;throw e;}
    }
    synchronized void up()throws Exception{
        if(held||uncertain){try{send(2,x,y);held=false;uncertain=false;}catch(Exception e){uncertain=true;throw e;}}
    }
}
