import os
P={
"androidx.test.platform.app.InstrumentationRegistry":"public final class InstrumentationRegistry{static android.app.Instrumentation i;public static android.app.Instrumentation getInstrumentation(){return i;}public static void registerInstance(android.app.Instrumentation a,android.os.Bundle b){i=a;}}",
"androidx.test.runner.lifecycle.Stage":"public enum Stage{PRE_ON_CREATE,CREATED,STARTED,RESUMED,PAUSED,STOPPED,RESTARTED,DESTROYED}",
"androidx.test.runner.lifecycle.ApplicationStage":"public enum ApplicationStage{PRE_ON_CREATE,CREATED}",
"androidx.test.runner.lifecycle.ActivityLifecycleCallback":"public interface ActivityLifecycleCallback{void onActivityLifecycleChanged(android.app.Activity a,Stage s);}",
"androidx.test.runner.lifecycle.ActivityLifecycleMonitor":"public interface ActivityLifecycleMonitor{void addLifecycleCallback(ActivityLifecycleCallback c);void removeLifecycleCallback(ActivityLifecycleCallback c);Stage getLifecycleStageOf(android.app.Activity a);java.util.Collection<android.app.Activity> getActivitiesInStage(Stage s);}",
"androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry":"public final class ActivityLifecycleMonitorRegistry{static ActivityLifecycleMonitor i;public static ActivityLifecycleMonitor getInstance(){return i;}public static void registerInstance(ActivityLifecycleMonitor m){i=m;}}",
"androidx.test.runner.lifecycle.ApplicationLifecycleMonitor":"public interface ApplicationLifecycleMonitor{}",
"androidx.test.runner.lifecycle.ApplicationLifecycleMonitorRegistry":"public final class ApplicationLifecycleMonitorRegistry{public static void registerInstance(ApplicationLifecycleMonitor m){}}",
"androidx.test.internal.runner.lifecycle.ActivityLifecycleMonitorImpl":"import androidx.test.runner.lifecycle.*;public class ActivityLifecycleMonitorImpl implements ActivityLifecycleMonitor{java.util.Map<android.app.Activity,Stage> m=new java.util.LinkedHashMap<>();public void signalLifecycleChange(Stage s,android.app.Activity a){m.put(a,s);}public void addLifecycleCallback(ActivityLifecycleCallback c){}public void removeLifecycleCallback(ActivityLifecycleCallback c){}public Stage getLifecycleStageOf(android.app.Activity a){return m.get(a);}public java.util.Collection<android.app.Activity> getActivitiesInStage(Stage s){java.util.List<android.app.Activity> l=new java.util.ArrayList<>();for(java.util.Map.Entry<android.app.Activity,Stage> e:m.entrySet())if(e.getValue()==s)l.add(e.getKey());return l;}}",
"androidx.test.internal.runner.lifecycle.ApplicationLifecycleMonitorImpl":"public class ApplicationLifecycleMonitorImpl implements androidx.test.runner.lifecycle.ApplicationLifecycleMonitor{public void signalLifecycleChange(android.app.Application a,androidx.test.runner.lifecycle.ApplicationStage s){}}",
"androidx.test.runner.intent.IntentMonitor":"public interface IntentMonitor{}",
"androidx.test.runner.intent.IntentMonitorRegistry":"public final class IntentMonitorRegistry{public static void registerInstance(IntentMonitor m){}}",
"androidx.test.internal.runner.intent.IntentMonitorImpl":"public class IntentMonitorImpl implements androidx.test.runner.intent.IntentMonitor{public void signalIntent(android.content.Intent i){}}",
"androidx.test.runner.intent.IntentStubber":"public interface IntentStubber{android.app.Instrumentation.ActivityResult getActivityResultForIntent(android.content.Intent i);}",
"androidx.test.runner.intent.IntentStubberRegistry":"public final class IntentStubberRegistry{public static boolean isLoaded(){return false;}public static IntentStubber getInstance(){return null;}}",
"androidx.test.internal.platform.os.ControlledLooper":"public interface ControlledLooper{}",
"androidx.test.internal.platform.ThreadChecker":"public interface ThreadChecker{}",
"androidx.test.internal.platform.app.ActivityInvoker":"public interface ActivityInvoker{}",
"androidx.test.internal.platform.content.PermissionGranter":"public interface PermissionGranter{}",
"androidx.test.platform.ui.UiController":"public interface UiController{}",
}
for k,v in P.items():
    p,n=k.rsplit(".",1);d="src/"+p.replace(".","/");os.makedirs(d,exist_ok=True);open(f"{d}/{n}.java","w").write(f"package {p};{v}")
