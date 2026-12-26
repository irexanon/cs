package black.android.hardware.display;

import android.os.IInterface;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.hardware.display.DisplayManagerGlobal")
public interface DisplayManagerGlobalContext {
  @BFieldSetNotProcess
  void _set_mDm(final Object value);

  @BFieldCheckNotProcess
  Field _check_mDm();

  @BFieldNotProcess
  IInterface mDm();
}
