package com.mazdaobdlab;
import android.app.*;
import android.os.*;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.widget.*;
import java.util.*;
import java.io.*;
import java.util.concurrent.*;
public class MainActivity extends Activity {
 final ExecutorService worker=Executors.newSingleThreadExecutor();
 volatile BluetoothSocket socket; TextView log, dashboard; Spinner devices; EditText command;
 final ArrayList<BluetoothDevice> paired=new ArrayList<>();
 final TreeSet<Integer> supported=new TreeSet<>();
 final StringBuilder history=new StringBuilder();
 boolean demo=false;
 void line(String s){runOnUiThread(()->{history.append(s).append("\n");log.append(s+"\n");});}
 void task(Callable<Void> c){worker.submit(()->{try{c.call();}catch(Exception e){line("Errore: "+e);closeSocket();}});}
 void closeSocket(){try{if(socket!=null)socket.close();}catch(Exception ignored){} socket=null;}
 void button(LinearLayout l,String name,Runnable r){Button b=new Button(this);b.setText(name);b.setOnClickListener(v->r.run());l.addView(b);}
 public void onCreate(Bundle b){super.onCreate(b);ScrollView sc=new ScrollView(this);LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(24,40,24,24);sc.addView(l);setContentView(sc);
 TextView title=new TextView(this);title.setText("Mazda OBD Lab • V1.0 alpha");title.setTextSize(25);l.addView(title);
 devices=new Spinner(this);l.addView(devices);
 button(l,"Dispositivi Bluetooth associati",()->refresh());
 button(l,"Connetti e inizializza",()->{int i=devices.getSelectedItemPosition();if(i>=0&&i<paired.size()){BluetoothDevice d=paired.get(i);task(()->{closeSocket();demo=false; supported.clear();socket=d.createRfcommSocketToServiceRecord(UUID.fromString("00001101-0000-1000-8000-00805F9B34FB"));socket.connect();init();return null;});}});
 button(l,"Simulazione",()->task(()->{closeSocket();demo=true;supported.clear();init();return null;}));
 button(l,"Scansione PID standard",()->task(()->{scan();return null;}));
 button(l,"Aggiorna dashboard",()->task(()->{readAll();return null;}));
 button(l,"Test Mazda DPF (sperimentale)",()->task(()->{query("220434");query("220432");return null;}));
 dashboard=new TextView(this);dashboard.setTextSize(19);l.addView(dashboard);
 command=new EditText(this);command.setHint("PID di lettura, es. 01A6");l.addView(command);
 button(l,"Invia comando di lettura",()->{String c=command.getText().toString().replace(" ","").toUpperCase(Locale.ROOT);if(c.matches("01[0-9A-F]{2}|22[0-9A-F]{4}|03|07|0A"))task(()->{query(c);return null;});else line("Comando non consentito");});
 button(l,"Esporta log",()->{Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(Intent.EXTRA_TEXT,history.toString());startActivity(Intent.createChooser(i,"Esporta sessione"));});
 button(l,"Disconnetti",()->{closeSocket();task(()->{demo=false;supported.clear();line("Disconnesso");return null;});});
 log=new TextView(this);log.setTextIsSelectable(true);l.addView(log);refresh();}
 void refresh(){if(Build.VERSION.SDK_INT>=31&&checkSelfPermission("android.permission.BLUETOOTH_CONNECT")!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT"},1);return;}try{BluetoothManager m=getSystemService(BluetoothManager.class);BluetoothAdapter a=m.getAdapter();paired.clear();ArrayList<String> names=new ArrayList<>();if(a!=null)for(BluetoothDevice d:a.getBondedDevices()){paired.add(d);names.add(d.getName()+" "+d.getAddress());}devices.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,names));}catch(Exception e){line(e.toString());}}
 public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(g.length>0&&g[0]==0)refresh();}
 void init()throws Exception{for(String c:new String[]{"ATZ","ATI","ATE0","ATL0","ATS1","ATH0","ATSP0","0100","ATDP","ATRV"})query(c);}
 String query(String c)throws Exception{String r;if(demo){switch(c){case "0100":r="41 00 08 18 00 00";break;case "0105":r="41 05 7F";break;case "010C":r="41 0C 1E 78";break;case "010D":r="41 0D 4E";break;default:r=c.startsWith("AT")?"SIM OK":"NO DATA";}}else{BluetoothSocket s=socket;if(s==null)throw new IOException("Connettere ELM327");s.getOutputStream().write((c+"\r").getBytes(java.nio.charset.StandardCharsets.US_ASCII));InputStream in=s.getInputStream();StringBuilder b=new StringBuilder();long end=SystemClock.elapsedRealtime()+8000;boolean done=false;while(SystemClock.elapsedRealtime()<end){if(in.available()>0){int x=in.read();if(x<0)break;if(x==62){done=true;break;}b.append((char)x);}else Thread.sleep(15);}if(!done)throw new IOException("Timeout ELM327");r=b.toString();}line((demo?"[SIM] ":"")+c+" → "+r.trim());return r;}
 String payload(String response,String prefix){for(String l:response.split("[\\r\\n]+")){String s=l.replace(" ","").trim().toUpperCase(Locale.ROOT);if(s.startsWith(prefix)&&s.matches("[0-9A-F]+"))return s.substring(prefix.length());}return "";}
 void scan()throws Exception{supported.clear();for(int base=0;base<=224;base+=32){String pid=String.format(Locale.ROOT,"%02X",base);String p=payload(query("01"+pid),"41"+pid);if(p.length()<8)break;long bits=Long.parseLong(p.substring(0,8),16);for(int i=1;i<=32;i++)if((bits&(1L<<(32-i)))!=0)supported.add(base+i);if((bits&1)==0)break;}line("PID supportati: "+supported.size());readAll();}
 void readAll()throws Exception{StringBuilder out=new StringBuilder(demo?"SIMULAZIONE\n":"DATI OBD\n");for(int pid:supported){if(pid%32==0)continue;String h=String.format(Locale.ROOT,"%02X",pid);String p=payload(query("01"+h),"41"+h);if(p.length()<2)continue;int a=Integer.parseInt(p.substring(0,2),16);int b=p.length()>=4?Integer.parseInt(p.substring(2,4),16):0;String v;switch(pid){case 4:v="Carico: "+a*100.0/255+" %";break;case 5:v="Refrigerante: "+(a-40)+" °C";break;case 12:v="Regime: "+(256*a+b)/4.0+" rpm";break;case 13:v="Velocità: "+a+" km/h";break;case 47:v="Carburante: "+a*100.0/255+" %";break;case 166:v=p.length()>=8?"Contachilometri: "+Long.parseLong(p.substring(0,8),16)/10.0+" km":"ODO: risposta incompleta";break;default:v="PID "+h+": "+p+" (grezzo)";}out.append(v).append("\n");}runOnUiThread(()->dashboard.setText(out.toString()));}
 protected void onDestroy(){closeSocket();worker.shutdownNow();super.onDestroy();}
}
