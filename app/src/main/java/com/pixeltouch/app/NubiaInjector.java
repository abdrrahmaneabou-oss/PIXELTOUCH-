package com.pixeltouch.app;

import android.os.IBinder;
import android.os.Parcel;
import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuBinderWrapper;
import rikka.shizuku.SystemServiceHelper;

/** Experimental vendor path verified against the uploaded PixelTrigger DEX.
 * Fixed vendor slot: deliberately does not claim multi-pointer support.
 * No shoulder event listeners, key mappings, or coordinate transforms.
 */
final class NubiaInjector {
    private final IBinder input;
    private boolean held;
    private boolean uncertain;
    private int x,y;
    NubiaInjector() throws Exception {
        if(!Shizuku.pingBinder() || Shizuku.checkSelfPermission()!=0)
            throw new IllegalStateException("Shizuku permission required");
        if(Shizuku.getUid()!=2000) throw new IllegalStateException("ADB shell mode required");
        IBinder raw=SystemServiceHelper.getSystemService("input");
        if(raw==null || !"android.hardware.input.IInputManager".equals(raw.getInterfaceDescriptor()))
            throw new IllegalStateException("Input binder unavailable");
        input=new ShizukuBinderWrapper(raw);
    }
    private void send(int action,int x,int y) throws Exception {
        Parcel p=Parcel.obtain(),r=Parcel.obtain();
        try {
            p.writeInterfaceToken("android.hardware.input.IInputManager");
            p.writeInt(-4);p.writeInt(action);p.writeInt(1);p.writeInt(-2);p.writeInt(x);p.writeInt(y);
            if(!input.transact(126,p,r,0))throw new IllegalStateException("Vendor transaction rejected");
            r.readException();
        } finally {r.recycle();p.recycle();}
    }
    synchronized void down(int px,int py) throws Exception {
        if(held||uncertain) throw new IllegalStateException("Vendor slot busy or uncertain; no second DOWN");
        x=px;y=py;held=true;
        try {send(0,x,y);} catch(Exception e){uncertain=true;try{up();}catch(Exception release){e.addSuppressed(release);}throw e;}
    }
    synchronized boolean needsRelease(){return held||uncertain;}
    synchronized void up() throws Exception {
        if(held||uncertain){try{send(2,x,y);held=false;uncertain=false;}catch(Exception e){uncertain=true;throw e;}}
    }
}
