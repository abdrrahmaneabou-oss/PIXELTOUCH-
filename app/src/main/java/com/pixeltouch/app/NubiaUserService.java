package com.pixeltouch.app;
import android.os.*;

/** Shizuku UserService, not an Android application Service. */
public final class NubiaUserService extends Binder {
    static final String DESCRIPTOR="com.pixeltouch.app.INubiaProbe";
    static final int INFO=FIRST_CALL_TRANSACTION,DOWN=INFO+1,UP=INFO+2;
    private NubiaInjector injector;
    public NubiaUserService(){}
    private NubiaInjector get()throws Exception{if(injector==null)injector=new NubiaInjector();return injector;}
    @Override protected synchronized boolean onTransact(int code,Parcel data,Parcel reply,int flags)throws RemoteException{
        if(code==INTERFACE_TRANSACTION){reply.writeString(DESCRIPTOR);return true;}
        if(code==16777114){try{if(injector!=null)injector.up();}catch(Exception ignored){}System.exit(0);return true;}
        if(code!=INFO&&code!=DOWN&&code!=UP)return super.onTransact(code,data,reply,flags);
        data.enforceInterface(DESCRIPTOR);
        try{
            if(code==INFO){String info="UID "+android.os.Process.myUid()+" / "+get().kind();reply.writeNoException();reply.writeString(info);}
            else if(code==DOWN){get().down(data.readInt(),data.readInt());reply.writeNoException();}
            else{if(injector!=null)injector.up();reply.writeNoException();}
        }catch(Exception e){reply.writeException(new IllegalStateException(e.getClass().getSimpleName()+": "+e.getMessage()));}
        return true;
    }
}
