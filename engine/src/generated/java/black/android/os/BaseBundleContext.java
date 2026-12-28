package black.android.os;

import android.os.Parcel;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.os.BaseBundle")
public interface BaseBundleContext {
  @BFieldSetNotProcess
  void _set_mParcelledData(final Object value);

  @BFieldCheckNotProcess
  Field _check_mParcelledData();

  @BFieldNotProcess
  Parcel mParcelledData();
}
