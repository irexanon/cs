package black.android.app;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BConstructorNotProcess;
import java.io.File;

@BClassNameNotProcess("android.app.SharedPreferencesImpl")
public interface SharedPreferencesImplStatic {
  @BConstructorNotProcess
  SharedPreferencesImpl _new(File File0, int int1);
}
