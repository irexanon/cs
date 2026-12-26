package black.android.app;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.app.ActivityTaskManager")
public interface ActivityTaskManagerStatic {
  @BMethodCheckNotProcess
  Method _check_getService();

  Object getService();

  @BFieldSetNotProcess
  void _set_IActivityTaskManagerSingleton(final Object value);

  @BFieldCheckNotProcess
  Field _check_IActivityTaskManagerSingleton();

  @BFieldNotProcess
  Object IActivityTaskManagerSingleton();
}
