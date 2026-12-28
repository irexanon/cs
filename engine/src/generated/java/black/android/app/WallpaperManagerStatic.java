package black.android.app;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.app.WallpaperManager")
public interface WallpaperManagerStatic {
  @BFieldSetNotProcess
  void _set_sGlobals(final Object value);

  @BFieldCheckNotProcess
  Field _check_sGlobals();

  @BFieldNotProcess
  Object sGlobals();
}
