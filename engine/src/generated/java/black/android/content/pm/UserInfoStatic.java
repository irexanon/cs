package black.android.content.pm;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BConstructorNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Integer;
import java.lang.Object;
import java.lang.String;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.content.pm.UserInfo")
public interface UserInfoStatic {
  @BFieldSetNotProcess
  void _set_FLAG_PRIMARY(final Object value);

  @BFieldCheckNotProcess
  Field _check_FLAG_PRIMARY();

  @BFieldNotProcess
  Integer FLAG_PRIMARY();

  @BConstructorNotProcess
  Object _new(int id, String name, int flags);
}
