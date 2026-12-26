package black.android.os;

import android.os.Handler;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.os.Handler")
public interface HandlerContext {
  @BFieldSetNotProcess
  void _set_mCallback(final Object value);

  @BFieldCheckNotProcess
  Field _check_mCallback();

  @BFieldNotProcess
  Handler.Callback mCallback();
}
