package black.android.app;

import android.os.IInterface;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.app.ActivityManagerNative")
public interface ActivityManagerNativeStatic {
  @BMethodCheckNotProcess
  Method _check_getDefault();

  IInterface getDefault();

  @BFieldSetNotProcess
  void _set_gDefault(final Object value);

  @BFieldCheckNotProcess
  Field _check_gDefault();

  @BFieldNotProcess
  Object gDefault();
}
