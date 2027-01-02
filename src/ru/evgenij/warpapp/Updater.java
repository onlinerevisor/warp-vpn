package ru.evgenij.warpapp;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.provider.Settings;
import android.view.WindowManager;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
public class Updater{
 public static void check(Activity a){
  new Thread(()->{try{
   HttpURLConnection c=(HttpURLConnection)new URL("https://onlinerevisor.github.io/moya-kvartira/versions.json").openConnection();
   c.setConnectTimeout(10000);c.setReadTimeout(10000);
   JSONObject o=new JSONObject(new String(c.getInputStream().readAllBytes(),StandardCharsets.UTF_8)).getJSONObject("warp");
   int remote=o.optInt("version",0);
   int cur=a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionCode;
   if(remote<=cur)return;
   String url=o.optString("url","");
   a.runOnUiThread(()->{if(a.isFinishing()||a.isDestroyed())return;
    new AlertDialog.Builder(a).setTitle("Доступно обновление")
    .setMessage("Новая версия "+remote+".0 (у тебя "+cur+".0). Скачается и установится поверх, данные сохранятся. Не закрывай приложение, пока идёт скачивание.")
    .setPositiveButton("Обновить",(d,w)->download(a,url))
    .setNegativeButton("Позже",null).show();});
  }catch(Exception e){}}).start();}
 static void download(Activity a,String url){
  // Без разрешения «установка из неизвестных источников» установщик на Xiaomi молча не открывается.
  if(!a.getPackageManager().canRequestPackageInstalls()){
   new AlertDialog.Builder(a).setTitle("Нужно разрешение на установку")
    .setMessage("Android не разрешает этому приложению устанавливать обновления. Открой настройки, включи «Разрешить установку приложений» для этого приложения, вернись сюда и нажми «Обновить» ещё раз.")
    .setPositiveButton("Открыть настройки",(d,w)->{
      try{a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.getPackageName())));}
      catch(Exception e){error(a,"Не удалось открыть настройки: "+e.getMessage(),url);}})
    .setNegativeButton("Позже",null).show();
   return;}
  ProgressDialog pd=new ProgressDialog(a);
  pd.setTitle("Скачиваю обновление");
  pd.setMessage("Подготовка… Не закрывай приложение.");
  pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
  pd.setMax(100);pd.setCancelable(false);
  pd.show();
  if(pd.getWindow()!=null)pd.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  new Thread(()->{try{
   HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
   c.setConnectTimeout(20000);c.setReadTimeout(60000);
   c.setRequestProperty("Cache-Control","no-cache");
   int code=c.getResponseCode();
   if(code!=200)throw new IOException("Сервер ответил "+code);
   long total=c.getContentLengthLong();
   File dir=new File(a.getCacheDir(),"pdf");dir.mkdirs();File f=new File(dir,"update.apk");
   long done=0;long lastUi=0;
   try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(f)){
    byte[] buf=new byte[65536];int n;
    while((n=in.read(buf))>0){out.write(buf,0,n);done+=n;
     long now=System.currentTimeMillis();
     if(now-lastUi>300){lastUi=now;long d=done;
      a.runOnUiThread(()->{if(total>0){pd.setProgress((int)(d*100/total));
        pd.setMessage("Скачано "+mb(d)+" из "+mb(total)+" МБ. Не закрывай приложение.");}
       else pd.setMessage("Скачано "+mb(d)+" МБ. Не закрывай приложение.");});}}
   }
   if(total>0&&done!=total)throw new IOException("Скачалось не полностью: "+done+" из "+total+" байт");
   if(done<10000)throw new IOException("Файл обновления слишком маленький: "+done+" байт");
   a.runOnUiThread(()->{pd.dismiss();
    try{
     Uri uri=Uri.parse("content://"+a.getPackageName()+".files/update.apk");
     Intent i=new Intent(Intent.ACTION_VIEW);
     i.setDataAndType(uri,"application/vnd.android.package-archive");
     i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_ACTIVITY_NEW_TASK);
     i.setClipData(ClipData.newRawUri("update",uri));
     a.startActivity(i);
    }catch(Exception e){error(a,"Скачалось, но установщик не открылся: "+e.getMessage(),url);}});
  }catch(Exception e){
   a.runOnUiThread(()->{pd.dismiss();
    error(a,"Не удалось скачать обновление: "+e.getClass().getSimpleName()+" "+(e.getMessage()==null?"":e.getMessage()),url);});
  }}).start();}
 static String mb(long b){return String.format(java.util.Locale.US,"%.1f",b/1048576.0);}
 static void error(Activity a,String msg,String url){
  if(a.isFinishing()||a.isDestroyed())return;
  new AlertDialog.Builder(a).setTitle("Обновление не получилось")
   .setMessage(msg+"\n\nПроверь интернет и попробуй ещё раз. Приложение при этом не закрывай.")
   .setPositiveButton("Ещё раз",(d,w)->download(a,url))
   .setNegativeButton("Позже",null).show();}
}
