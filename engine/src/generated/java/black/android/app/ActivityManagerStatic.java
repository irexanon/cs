package black.android.app;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Integer;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.app.ActivityManager")
public interface ActivityManagerStatic {
  @BFieldSetNotProcess
  void _set_START_INTENT_NOT_RESOLVED(final Object value);

  @BFieldCheckNotProcess
  Field _check_START_INTENT_NOT_RESOLVED();

  @BFieldNotProcess
  Integer START_INTENT_NOT_RESOLVED();

  @BFieldSetNotProcess
  void _set_START_NOT_CURRENT_USER_ACTIVITY(final Object value);

  @BFieldCheckNotProcess
  Field _check_START_NOT_CURRENT_USER_ACTIVITY();

  @BFieldNotProcess
  Integer START_NOT_CURRENT_USER_ACTIVITY();

  @BFieldSetNotProcess
  void _set_START_SUCCESS(final Object value);

  @BFieldCheckNotProcess
  Field _check_START_SUCCESS();

  @BFieldNotProcess
  Integer START_SUCCESS();

  @BFieldSetNotProcess
  void _set_START_TASK_TO_FRONT(final Object value);

  @BFieldCheckNotProcess
  Field _check_START_TASK_TO_FRONT();

  @BFieldNotProcess
  Integer START_TASK_TO_FRONT();
}
