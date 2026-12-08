package com.theodor.protogen;

import android.Manifest;
import android.app.*;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.webkit.*;
import android.view.View;
import androidx.webkit.*;
import org.json.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Origin-restricted WebView bridge. Firmware stays on the existing V5 protocol. */
public class MainActivity extends Activity {
    static final String ORIGIN="https://appassets.androidplatform.net";
    static final UUID SERVICE=UUID.fromString("2f7c0001-a1b2-4cc3-8dde-123456789abc"), RX=UUID.fromString("2f7c0002-a1b2-4cc3-8dde-123456789abc"), TX=UUID.fromString("2f7c0003-a1b2-4cc3-8dde-123456789abc"), CCC=UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    WebView web; Handler h=new Handler(Looper.getMainLooper()); BluetoothAdapter adapter; BluetoothGatt gatt; BluetoothGattCharacteristic rx; boolean ready=false, scanning=false, writing=false; int connectId=-1; int writeId=-1,offset=0; byte[] data; long generation=0; JavaScriptReplyProxy proxy; ValueCallback<Uri[]> chooser; PermissionRequest mic; String exportData; int exportId=-1; boolean dead=false;
    final LinkedHashMap<String,BluetoothDevice> devices=new LinkedHashMap<>();
    @Override public void onCreate(Bundle state){super.onCreate(state); getWindow().setStatusBarColor(0xff080e19);getWindow().setNavigationBarColor(0xff080e19);web=new WebView(this);setContentView(web);adapter=((BluetoothManager)getSystemService(BLUETOOTH_SERVICE)).getAdapter();
        WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(true);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setMediaPlaybackRequiresUserGesture(true);
        WebViewAssetLoader loader=new WebViewAssetLoader.Builder().addPathHandler("/assets/",new WebViewAssetLoader.AssetsPathHandler(this)).build();
        web.setWebViewClient(new WebViewClient(){@Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){return loader.shouldInterceptRequest(r.getUrl());}@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){if(!r.isForMainFrame())return false;Uri u=r.getUrl();if("https".equals(u.getScheme())&&"appassets.androidplatform.net".equals(u.getHost()))return false;if("https".equals(u.getScheme()))try{startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(Exception ignored){}return true;}});
        web.setWebChromeClient(new WebChromeClient(){
          @Override public boolean onShowFileChooser(WebView w,ValueCallback<Uri[]> cb,FileChooserParams p){if(chooser!=null)chooser.onReceiveValue(null);chooser=cb;try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,p.getMode()==FileChooserParams.MODE_OPEN_MULTIPLE);String[] types=p.getAcceptTypes();if(types.length>0&&types[0].startsWith("audio/"))i.setType("audio/*");startActivityForResult(i,11);}catch(Exception e){chooser.onReceiveValue(null);chooser=null;}return true;}
          @Override public void onPermissionRequest(PermissionRequest p){runOnUiThread(()->{if(!ORIGIN.equals(p.getOrigin().toString())&&! (ORIGIN+"/").equals(p.getOrigin().toString())){p.deny();return;}if(!Arrays.asList(p.getResources()).contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)){p.deny();return;}if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)p.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});else{mic=p;requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},22);}});}
          @Override public void onPermissionRequestCanceled(PermissionRequest p){if(mic==p)mic=null;}
        });
        if(!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)){new AlertDialog.Builder(this).setMessage("Update Android System WebView to use Theodor.").setPositiveButton("Close",(d,w)->finish()).show();return;}
        WebViewCompat.addWebMessageListener(web,"TheodorNative",Collections.singleton(ORIGIN),(v,message,origin,main,reply)->{if(!main)return;proxy=reply;try{handle(new JSONObject(message.getData()));}catch(Exception e){event("error",e.toString());}});
        NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("events","Theodor events",NotificationManager.IMPORTANCE_LOW));
        web.loadUrl(ORIGIN+"/assets/index.html");
    }
    void emit(JSONObject j){if(proxy!=null)try{proxy.postMessage(j.toString());}catch(Exception ignored){}}
    void result(int id,boolean ok,String value){try{emit(new JSONObject().put("id",id).put("ok",ok).put("value",value));}catch(Exception ignored){}}
    void event(String kind,String value){try{emit(new JSONObject().put("event",kind).put("value",value));}catch(Exception ignored){}}
    void handle(JSONObject j)throws Exception{int id=j.optInt("id",-1);String op=j.getString("op");switch(op){
        case "connect": if(ready){result(id,true,"ESP32");break;} if(connectId!=-1){result(id,false,"Already connecting");break;}connectId=id;ensureBluetooth();break;
        case "disconnect": close("Disconnected");result(id,true,"");break;
        case "status":result(id,true,ready?"connected":"offline");break;
        case "write": if(!ready||rx==null){result(id,false,"Not connected");break;}if(writing){result(id,false,"BLE busy");break;}String text=j.getString("value");if(text.length()>1024){result(id,false,"Packet too long");break;}data=text.getBytes(StandardCharsets.UTF_8);offset=0;writeId=id;writing=true;writeNext();break;
        case "notify": if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){result(id,false,"Notifications not permitted");break;} Intent open=new Intent(this,MainActivity.class);PendingIntent pi=PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);getSystemService(NotificationManager.class).notify(j.optInt("slot",1),new Notification.Builder(this,"events").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Theodor").setContentText(j.optString("value")).setContentIntent(pi).setAutoCancel(true).build());result(id,true,"");break;
        case "notificationPermission": if(Build.VERSION.SDK_INT>=33)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},23);result(id,true,"");break;
        case "export": if(exportId!=-1){result(id,false,"Export already open");break;}exportId=id;exportData=j.getString("value");Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,j.optString("name","theodor.json"));startActivityForResult(i,12);break;
        case "haptic":web.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);result(id,true,"");break;
        default:result(id,false,"Unknown operation");
    }}
    void ensureBluetooth(){if(adapter==null){failConnect("Bluetooth unavailable");return;}ArrayList<String> perms=new ArrayList<>();String[] required=Build.VERSION.SDK_INT>=31?new String[]{Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_CONNECT}:new String[]{Manifest.permission.ACCESS_FINE_LOCATION};for(String p:required)if(checkSelfPermission(p)!=PackageManager.PERMISSION_GRANTED)perms.add(p);if(!perms.isEmpty()){requestPermissions(perms.toArray(new String[0]),21);return;}if(!adapter.isEnabled()){try{startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),13);}catch(Exception e){failConnect("Enable Bluetooth first");}return;}scan();}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==21){for(int x:g)if(x!=PackageManager.PERMISSION_GRANTED){failConnect("Bluetooth permission denied");return;}if(g.length==0)failConnect("Bluetooth permission cancelled");else ensureBluetooth();}if(r==22&&mic!=null){if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)mic.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});else mic.deny();mic=null;}}
    final ScanCallback scanCallback=new ScanCallback(){@Override public void onScanResult(int type,ScanResult r){h.post(()->{if(scanning)devices.put(r.getDevice().getAddress(),r.getDevice());});}@Override public void onScanFailed(int e){h.post(()->failConnect("Scan failed: "+e));}};
    void scan(){try{devices.clear();scanning=true;adapter.getBluetoothLeScanner().startScan(Collections.singletonList(new ScanFilter.Builder().setServiceUuid(new ParcelUuid(SERVICE)).build()),new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),scanCallback);long token=++generation;h.postDelayed(()->{if(token==generation&&scanning)pickDevice();},5000);}catch(Exception e){failConnect(e.toString());}}
    void stopScan(){if(scanning){scanning=false;try{adapter.getBluetoothLeScanner().stopScan(scanCallback);}catch(Exception ignored){}}}
    void pickDevice(){stopScan();if(devices.isEmpty()){failConnect("No compatible ESP32 found. Check power and firmware.");return;}BluetoothDevice[] arr=devices.values().toArray(new BluetoothDevice[0]);String[] names=new String[arr.length];for(int n=0;n<arr.length;n++)names[n]=(arr[n].getName()==null?"ESP32":arr[n].getName())+" · "+arr[n].getAddress();new AlertDialog.Builder(this).setTitle("Connect to ESP32").setItems(names,(d,w)->connect(arr[w])).setOnCancelListener(d->failConnect("Cancelled")).setNegativeButton("Cancel",(d,w)->failConnect("Cancelled")).show();}
    void connect(BluetoothDevice d){try{long token=++generation;gatt=d.connectGatt(this,false,callback,BluetoothDevice.TRANSPORT_LE);h.postDelayed(()->{if(token==generation&&!ready)failConnect("Connection timed out");},15000);}catch(Exception e){failConnect(e.toString());}}
    final BluetoothGattCallback callback=new BluetoothGattCallback(){
        @Override public void onConnectionStateChange(BluetoothGatt g,int status,int state){h.post(()->{if(g!=gatt)return;if(status==BluetoothGatt.GATT_SUCCESS&&state==BluetoothProfile.STATE_CONNECTED){if(!g.discoverServices())failConnect("Service discovery failed");}else close("Bluetooth connection lost");});}
        @Override public void onServicesDiscovered(BluetoothGatt g,int status){h.post(()->{if(g!=gatt)return;BluetoothGattService s=g.getService(SERVICE);if(status!=0||s==null){failConnect("Incorrect firmware service");return;}rx=s.getCharacteristic(RX);BluetoothGattCharacteristic tx=s.getCharacteristic(TX);if(rx==null||tx==null||!g.setCharacteristicNotification(tx,true)){failConnect("Missing RX/TX");return;}BluetoothGattDescriptor c=tx.getDescriptor(CCC);if(c==null){failConnect("Missing notification descriptor");return;}c.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);if(!g.writeDescriptor(c))failConnect("Cannot enable notifications");});}
        @Override public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int status){h.post(()->{if(g!=gatt)return;if(status!=0){failConnect("Notification setup failed");return;}ready=true;int id=connectId;connectId=-1;result(id,true,"ESP32");event("connected","ESP32");});}
        @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c){byte[] b=c.getValue();if(b!=null)receive(g,b.clone());}
        @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] b){receive(g,b.clone());}
        @Override public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic c,int status){h.post(()->{if(g!=gatt||!writing)return;if(status!=0){close("BLE write failed: "+status);return;}h.postDelayed(()->{if(g==gatt&&writing)writeNext();},8);});}
    };
    void receive(BluetoothGatt g,byte[] b){h.post(()->{if(g==gatt)event("rx",new String(b,StandardCharsets.UTF_8));});}
    void writeNext(){if(!writing||!ready)return;if(offset>=data.length){writing=false;int id=writeId;writeId=-1;result(id,true,"");return;}int end=Math.min(offset+20,data.length);byte[] chunk=Arrays.copyOfRange(data,offset,end);offset=end;try{rx.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);rx.setValue(chunk);if(!gatt.writeCharacteristic(rx)){close("BLE write rejected");return;}int expected=offset;long token=generation;int id=writeId;h.postDelayed(()->{if(writing&&token==generation&&id==writeId&&offset==expected)close("BLE write timeout");},3500);}catch(Exception e){close(e.toString());}}
    void failConnect(String reason){close(reason);}
    void close(String reason){generation++;stopScan();boolean was=ready;ready=false;writing=false;rx=null;if(gatt!=null){BluetoothGatt old=gatt;gatt=null;try{old.disconnect();old.close();}catch(Exception ignored){}}if(connectId!=-1){result(connectId,false,reason);connectId=-1;}if(writeId!=-1){result(writeId,false,reason);writeId=-1;}if(was)event("disconnected",reason);}
    @Override protected void onActivityResult(int r,int c,Intent i){super.onActivityResult(r,c,i);if(r==13){if(c==RESULT_OK)ensureBluetooth();else failConnect("Bluetooth disabled");}if(r==11&&chooser!=null){Uri[] u=null;if(c==RESULT_OK&&i!=null){if(i.getClipData()!=null){u=new Uri[i.getClipData().getItemCount()];for(int n=0;n<u.length;n++)u[n]=i.getClipData().getItemAt(n).getUri();}else if(i.getData()!=null)u=new Uri[]{i.getData()};}chooser.onReceiveValue(u);chooser=null;}if(r==12){int id=exportId;exportId=-1;try{if(c!=RESULT_OK||i==null)throw new IOException("Export cancelled");try(OutputStream os=getContentResolver().openOutputStream(i.getData())){os.write(exportData.getBytes(StandardCharsets.UTF_8));}result(id,true,"Saved");}catch(Exception e){result(id,false,e.getMessage());}exportData=null;}}
    @Override public void onBackPressed(){if(web.canGoBack())web.goBack();else super.onBackPressed();}
    @Override protected void onDestroy(){dead=true;close("App closed");web.destroy();super.onDestroy();}
}
