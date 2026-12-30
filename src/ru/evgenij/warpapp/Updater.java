package ru.evgenij.warpapp;
import android.app.*;
import android.content.*;
import android.net.Uri;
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
   a.runOnUiThread(()->new AlertDialog.Builder(a).setTitle("Доступно обновление")
    .setMessage("Новая версия приложения. Установится поверх, данные сохранятся.")
    .setPositiveButton("Обновить",(d,w)->download(a,url))
    .setNegativeButton("Позже",null).show());
  }catch(Exception e){}}).start();}
 static void download(Activity a,String url){
  new Thread(()->{try{
   HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
   c.setConnectTimeout(15000);c.setReadTimeout(60000);
   File dir=new File(a.getCacheDir(),"pdf");dir.mkdirs();File f=new File(dir,"update.apk");
   try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(f)){in.transferTo(out);}
   Intent i=new Intent(Intent.ACTION_VIEW);
   i.setDataAndType(Uri.parse("content://"+a.getPackageName()+".files/update.apk"),"application/vnd.android.package-archive");
   i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_ACTIVITY_NEW_TASK);
   a.runOnUiThread(()->a.startActivity(i));
  }catch(Exception e){}}).start();}
}
