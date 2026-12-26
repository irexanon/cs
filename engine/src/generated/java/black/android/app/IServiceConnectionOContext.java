package black.android.app;

import android.content.ComponentName;
import android.os.IBinder;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Void;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.app.IServiceConnection")
public interface IServiceConnectionOContext {
  @BMethodCheckNotProcess
  Method _check_connected(ComponentName ComponentName0, IBinder IBinder1, boolean boolean2);

  Void connected(ComponentName ComponentName0, IBinder IBinder1, boolean boolean2);
}
