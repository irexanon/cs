package black.com.android.internal.app;

import android.os.IBinder;
import android.os.IInterface;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.reflect.Method;

@BClassNameNotProcess("com.android.internal.app.IAppOpsService$Stub")
public interface IAppOpsServiceStubStatic {
  @BMethodCheckNotProcess
  Method _check_asInterface(IBinder IBinder0);

  IInterface asInterface(IBinder IBinder0);
}
