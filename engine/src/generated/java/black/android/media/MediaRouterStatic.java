package black.android.media;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.media.MediaRouter")
public interface MediaRouterStatic {
  @BFieldSetNotProcess
  void _set_sStatic(final Object value);

  @BFieldCheckNotProcess
  Field _check_sStatic();

  @BFieldNotProcess
  Object sStatic();
}
