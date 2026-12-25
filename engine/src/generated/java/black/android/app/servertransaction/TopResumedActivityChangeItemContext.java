package black.android.app.servertransaction;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Boolean;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.app.servertransaction.TopResumedActivityChangeItem")
public interface TopResumedActivityChangeItemContext {
  @BFieldSetNotProcess
  void _set_mOnTop(final Object value);

  @BFieldCheckNotProcess
  Field _check_mOnTop();

  @BFieldNotProcess
  Boolean mOnTop();
}
