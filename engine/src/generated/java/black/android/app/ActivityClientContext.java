package black.android.app;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.app.ActivityClient")
public interface ActivityClientContext {
  @BFieldSetNotProcess
  void _set_INTERFACE_SINGLETON(final Object value);

  @BFieldCheckNotProcess
  Field _check_INTERFACE_SINGLETON();

  @BFieldNotProcess
  Object INTERFACE_SINGLETON();
}
