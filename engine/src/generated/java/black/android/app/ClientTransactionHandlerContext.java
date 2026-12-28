package black.android.app;

import android.os.IBinder;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Object;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.app.ClientTransactionHandler")
public interface ClientTransactionHandlerContext {
  @BMethodCheckNotProcess
  Method _check_getActivityClient(IBinder IBinder0);

  Object getActivityClient(IBinder IBinder0);
}
