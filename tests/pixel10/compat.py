from pathlib import Path
import subprocess
import tempfile
import os

root = Path(__file__).resolve().parents[2]
tmp = tempfile.TemporaryDirectory(prefix="p10-compat-")
base = Path(tmp.name)
out = base / "classes"
source = root / "compatLib/src/main/java/app/lawnchair/compatlib"
framework = root / "prebuilts/libs/framework-16.jar"

for path,content in {
'androidx.annotation.NonNull':'public @interface NonNull {}',
'androidx.annotation.Nullable':'public @interface Nullable {}',
'android.os.RemoteException':'public class RemoteException extends Exception {}',
'android.os.Handler':'public class Handler {}',
'android.os.IBinder':'public interface IBinder {}',
'android.util.Log':'public class Log { public static int w(String tag, String msg, Throwable ex) { return 0; } }',
'android.content.Context':'public class Context {}',
'android.view.RemoteAnimationAdapter':'public class RemoteAnimationAdapter {}',
'android.window.TaskSnapshot':'public class TaskSnapshot {}',
'android.window.IRemoteTransition':'public interface IRemoteTransition {}',
'android.app.IApplicationThread':'public interface IApplicationThread {}',
'android.window.RemoteTransition':'public record RemoteTransition(IRemoteTransition transition, android.app.IApplicationThread appThread, String debugName) {}',
'android.app.Activity':'public class Activity { public final android.os.IBinder token = new android.os.IBinder() {}; public android.os.IBinder getActivityToken(){ return token; } }',
'android.app.ActivityClient':'''public class ActivityClient {
 public static final ActivityClient client=new ActivityClient();
 public static ActivityClient getInstance(){return client;}
 public android.os.IBinder token;
 public void invalidateHomeTaskSnapshot(android.os.IBinder t){token=t;}
}''',
'android.app.ActivityManager':'''public class ActivityManager {
 public static class RunningTaskInfo {}
 public static class RecentTaskInfo {}
}''',
'android.app.IActivityTaskManager':'public interface IActivityTaskManager { android.window.TaskSnapshot getTaskSnapshot(int id, boolean low) throws android.os.RemoteException; }',
'android.app.ActivityTaskManager':'''import java.util.*;
public class ActivityTaskManager implements IActivityTaskManager {
 public static final ActivityTaskManager atm=new ActivityTaskManager();
 public static ActivityTaskManager getInstance(){return atm;}
 public static IActivityTaskManager getService(){return atm;}
 public boolean visible, lowRes;
 public int num, user, flags,id;
 public List<ActivityManager.RunningTaskInfo> running=new ArrayList<>();
 public List<ActivityManager.RecentTaskInfo> recent=new ArrayList<>();
 public android.window.TaskSnapshot snapshot=new android.window.TaskSnapshot();
 public android.window.TaskSnapshot getTaskSnapshot(int i,boolean l) throws android.os.RemoteException {
   id=i;lowRes=l;if(i==-1)throw new android.os.RemoteException();return snapshot;
 }
 public List<ActivityManager.RunningTaskInfo> getTasks(int n,boolean v) {num=n;visible=v;return running;}
 public List<ActivityManager.RecentTaskInfo> getRecentTasks(int n,int f,int u) {num=n;flags=f;user=u;return recent;}
}''',
'android.app.ActivityOptions':'''import android.content.Context;import android.os.Handler;
import android.view.RemoteAnimationAdapter;import android.window.RemoteTransition;
public class ActivityOptions {
 public interface OnAnimationStartedListener { void onAnimationStarted(long t); }
 public interface OnAnimationFinishedListener { void onAnimationFinished(long t); }
 public Handler handler; public int enter,exit,color;
 public RemoteTransition t;public RemoteAnimationAdapter a;
 public static ActivityOptions makeRemoteAnimation(RemoteAnimationAdapter a,RemoteTransition t) {
  ActivityOptions o=new ActivityOptions();o.t=t;o.a=a;return o;
 }
 public static ActivityOptions makeCustomAnimation(Context c,int enter,int exit,int color,Handler h,OnAnimationStartedListener a,OnAnimationFinishedListener b) {
  ActivityOptions o=new ActivityOptions();o.handler=h;o.enter=enter;o.exit=exit;o.color=color;a.onAnimationStarted(5);b.onAnimationFinished(10);return o;
 }
}''',
'checks.Run':'''import android.app.*;import android.os.*;import android.window.*;import android.view.*;import android.content.*;
import app.lawnchair.compatlib.*;import app.lawnchair.compatlib.sixteen.*;
public class Run {
 public static void main(String[] args){
 QuickstepCompatFactory factory=new QuickstepCompatFactoryVBaklava();
 ActivityManagerCompat m=factory.getActivityManagerCompat();
 ActivityOptionsCompat o=factory.getActivityOptionsCompat();
 Activity a=new Activity();
 m.invalidateHomeTaskSnapshot(a); assert ActivityClient.client.token==a.token;
 m.invalidateHomeTaskSnapshot(null);assert ActivityClient.client.token==null;
 ActivityTaskManager atm=ActivityTaskManager.atm;
 assert m.getRunningTask(true)==null && atm.num==1 && atm.visible;
 atm.running.add(new ActivityManager.RunningTaskInfo());
 assert m.getRunningTask(false)==atm.running.get(0) && !atm.visible;
 assert m.getRunningTasks(true)==atm.running && atm.visible && atm.num==3;
 assert m.getRecentTasks(9,20)==atm.recent && atm.num==9 && atm.user==20 && atm.flags==2;
 assert m.getTaskSnapshot(5,true,false)==atm.snapshot && atm.id==5 && atm.lowRes;
 assert m.getTaskSnapshot(-1,false,true)==null;
 IRemoteTransition tr=new IRemoteTransition(){};IApplicationThread th=new IApplicationThread(){};
 RemoteTransition rt=factory.getRemoteTransitionCompat().getRemoteTransition(tr,th,"desk");
 assert rt.transition()==tr && rt.appThread()==th && rt.debugName().equals("desk");
 RemoteAnimationAdapter adapter=new RemoteAnimationAdapter();
 ActivityOptions ao=o.makeRemoteAnimation(adapter,rt,"desk");assert ao.a==adapter && ao.t==rt;
 StringBuilder seq=new StringBuilder();Handler h=new Handler();
 ao=o.makeCustomAnimation(new Context(),6,7,h,()->seq.append(1),()->seq.append(2));
 assert seq.toString().equals("12") && ao.enter==6 && ao.exit==7 && ao.handler==h && ao.color==0;
 assert o.makeCustomAnimation(new Context(),8,9,h,null,null)!=null;
 System.out.println("PASS 12 checks on the actual compiled adapters with simulated 16 service endpoints");
 }
}'''
}.items():
 pkg,cls=path.rsplit('.',1);f=base/(path.replace('.','/')+'.java');f.parent.mkdir(exist_ok=True,parents=True);f.write_text('package '+pkg+';\n'+content+'\n')
subprocess.run(['javac', '-J-Xmx192m', '-proc:none', '-cp', framework, '-d', out,
                *source.rglob('*.java'), *base.glob('androidx/annotation/*.java')], check=True)
mocks = base / 'mocks'
subprocess.run(['javac', '-J-Xmx192m', '-proc:none', '-cp', out, '-d', mocks, *base.rglob('*.java')], check=True)
subprocess.run(['java', '-Xmx80m', '-ea', '-cp', os.pathsep.join(map(str, [mocks, out])), 'checks.Run'], check=True)
tmp.cleanup()
