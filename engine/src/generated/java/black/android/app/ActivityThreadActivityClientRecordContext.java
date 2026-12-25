package black.android.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.os.IBinder;
import android.view.Window;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Boolean;
import java.lang.Object;
import java.lang.String;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.app.ActivityThread$ActivityClientRecord")
public interface ActivityThreadActivityClientRecordContext {
  @BMethodCheckNotProcess
  Method _check_toString();

  String toString();

  @BFieldSetNotProcess
  void _set_activity(final Object value);

  @BFieldCheckNotProcess
  Field _check_activity();

  @BFieldNotProcess
  Activity activity();

  @BFieldSetNotProcess
  void _set_activityInfo(final Object value);

  @BFieldCheckNotProcess
  Field _check_activityInfo();

  @BFieldNotProcess
  ActivityInfo activityInfo();

  @BFieldSetNotProcess
  void _set_intent(final Object value);

  @BFieldCheckNotProcess
  Field _check_intent();

  @BFieldNotProcess
  Intent intent();

  @BFieldSetNotProcess
  void _set_isTopResumedActivity(final Object value);

  @BFieldCheckNotProcess
  Field _check_isTopResumedActivity();

  @BFieldNotProcess
  Boolean isTopResumedActivity();

  @BFieldSetNotProcess
  void _set_token(final Object value);

  @BFieldCheckNotProcess
  Field _check_token();

  @BFieldNotProcess
  IBinder token();

  @BFieldSetNotProcess
  void _set_packageInfo(final Object value);

  @BFieldCheckNotProcess
  Field _check_packageInfo();

  @BFieldNotProcess
  Object packageInfo();

  @BFieldSetNotProcess
  void _set_window(final Object value);

  @BFieldCheckNotProcess
  Field _check_window();

  @BFieldNotProcess
  Window window();

  @BFieldSetNotProcess
  void _set_mPreserveWindow(final Object value);

  @BFieldCheckNotProcess
  Field _check_mPreserveWindow();

  @BFieldNotProcess
  Boolean mPreserveWindow();
}
