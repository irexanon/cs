package black.android.util;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.util.Singleton")
public interface SingletonContext {
  @BMethodCheckNotProcess
  Method _check_get();

  Object get();

  @BFieldSetNotProcess
  void _set_mInstance(final Object value);

  @BFieldCheckNotProcess
  Field _check_mInstance();

  @BFieldNotProcess
  Object mInstance();
}
