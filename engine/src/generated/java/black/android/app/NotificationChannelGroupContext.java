package black.android.app;

import android.app.NotificationChannel;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.String;
import java.lang.reflect.Field;
import java.util.List;

@BClassNameNotProcess("android.app.NotificationChannelGroup")
public interface NotificationChannelGroupContext {
  @BFieldSetNotProcess
  void _set_mChannels(final Object value);

  @BFieldCheckNotProcess
  Field _check_mChannels();

  @BFieldNotProcess
  List<NotificationChannel> mChannels();

  @BFieldSetNotProcess
  void _set_mId(final Object value);

  @BFieldCheckNotProcess
  Field _check_mId();

  @BFieldNotProcess
  String mId();
}
