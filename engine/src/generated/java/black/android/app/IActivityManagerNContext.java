package black.android.app;

import android.content.Intent;
import android.os.IBinder;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Boolean;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.app.IActivityManager")
public interface IActivityManagerNContext {
  @BMethodCheckNotProcess
  Method _check_finishActivity(IBinder IBinder0, int int1, Intent Intent2, int int3);

  Boolean finishActivity(IBinder IBinder0, int int1, Intent Intent2, int int3);
}
