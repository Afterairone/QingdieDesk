package cn.afterair.desk;
import android.content.*;
import android.os.Build;
import java.security.*;
import java.security.cert.Certificate;
import java.io.*;
import java.util.*;
import java.math.BigInteger;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.*;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import io.github.muntashirakon.adb.*;
final class Wireless extends AbsAdbConnectionManager {
 private PrivateKey key;
 private Certificate cert;
 protected String getDeviceName(){return "AfterairDesk";}
 protected PrivateKey getPrivateKey(){return key;}
 protected Certificate getCertificate(){return cert;}
 Wireless(Context ctx)throws Exception{
   setApi(Build.VERSION.SDK_INT);setHostAddress("127.0.0.1");setTimeout(8,java.util.concurrent.TimeUnit.SECONDS);
   File file=new File(ctx.getNoBackupFilesDir(),"local.p12");
   KeyStore ks=KeyStore.getInstance("PKCS12");
   char[] pass=new char[0];
   if(file.exists()){
     try(InputStream in=new FileInputStream(file)){ks.load(in,pass);}
     key=(PrivateKey)ks.getKey("desk",pass);cert=ks.getCertificate("desk");
   }else{
     ks.load(null,pass);
     KeyPairGenerator gen=KeyPairGenerator.getInstance("RSA");gen.initialize(2048);
     KeyPair pair=gen.generateKeyPair();key=pair.getPrivate();
     X500Name name=new X500Name("CN=AfterairDesk");
     long now=System.currentTimeMillis();
     cert=new JcaX509CertificateConverter().getCertificate(new JcaX509v3CertificateBuilder(name,BigInteger.valueOf(now),
       new Date(now-86400000L),new Date(now+315360000000L),name,pair.getPublic())
       .build(new JcaContentSignerBuilder("SHA256withRSA").build(key)));
     ks.setKeyEntry("desk",key,pass,new Certificate[]{cert});
     File tmp=new File(file.getPath()+".tmp");
     try(OutputStream out=new FileOutputStream(tmp)){ks.store(out,pass);}
     if(!tmp.renameTo(file))throw new IOException();
   }
 }
 void activate(Context ctx,int port)throws Exception{
   if(Link.alive())return;
   if(port<1||port>65535||!connect("127.0.0.1",port))throw new IOException();
   String path=ctx.getApplicationInfo().sourceDir;
   if(path.contains("'"))throw new IOException();
   String cmd="shell:CLASSPATH='"+path+"' nohup setsid app_process /system/bin cn.afterair.desk.Link </dev/null >/dev/null 2>&1 & sleep 1";
   try(AdbStream stream=openStream(cmd)){
     for(int i=0;i<60&&!Link.alive();i++)Thread.sleep(100);
   }
   if(!Link.alive())throw new IOException("未收到服务连接");
 }
}
