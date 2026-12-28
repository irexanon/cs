package black.android.app;

import android.os.IInterface;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.app.ActivityClient$ActivityClientControllerSingleton")
public interface ActivityClientActivityClientControllerSingletonContext {
  @BFieldSetNotProcess
  void _set_mKnownInstance(final Object value);

  @BFieldCheckNotProcess
  Field _check_mKnownInstance();

  @BFieldNotProcess
  IInterface mKnownInstance();
}
