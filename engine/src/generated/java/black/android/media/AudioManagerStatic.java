package black.android.media;

import android.os.IInterface;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Object;
import java.lang.Void;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.media.AudioManager")
public interface AudioManagerStatic {
  @BMethodCheckNotProcess
  Method _check_getService();

  Void getService();

  @BFieldSetNotProcess
  void _set_sService(final Object value);

  @BFieldCheckNotProcess
  Field _check_sService();

  @BFieldNotProcess
  IInterface sService();
}
