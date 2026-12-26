package black.android.app;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Object;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.app.ActivityClient")
public interface ActivityClientStatic {
  @BMethodCheckNotProcess
  Method _check_getInstance();

  Object getInstance();

  @BMethodCheckNotProcess
  Method _check_getActivityClientController();

  Object getActivityClientController();

  @BMethodCheckNotProcess
  Method _check_setActivityClientController(Object iInterface);

  Object setActivityClientController(Object iInterface);
}
