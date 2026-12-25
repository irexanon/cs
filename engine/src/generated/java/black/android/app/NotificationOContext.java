package black.android.app;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.String;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.app.Notification")
public interface NotificationOContext {
  @BFieldSetNotProcess
  void _set_mChannelId(final Object value);

  @BFieldCheckNotProcess
  Field _check_mChannelId();

  @BFieldNotProcess
  String mChannelId();

  @BFieldSetNotProcess
  void _set_mGroupKey(final Object value);

  @BFieldCheckNotProcess
  Field _check_mGroupKey();

  @BFieldNotProcess
  String mGroupKey();
}
