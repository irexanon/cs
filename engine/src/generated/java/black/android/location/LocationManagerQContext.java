package black.android.location;

import android.util.ArrayMap;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.location.LocationManager")
public interface LocationManagerQContext {
  @BFieldSetNotProcess
  void _set_mGnssNmeaListeners(final Object value);

  @BFieldCheckNotProcess
  Field _check_mGnssNmeaListeners();

  @BFieldNotProcess
  ArrayMap mGnssNmeaListeners();

  @BFieldSetNotProcess
  void _set_mGnssStatusListeners(final Object value);

  @BFieldCheckNotProcess
  Field _check_mGnssStatusListeners();

  @BFieldNotProcess
  ArrayMap mGnssStatusListeners();

  @BFieldSetNotProcess
  void _set_mGpsNmeaListeners(final Object value);

  @BFieldCheckNotProcess
  Field _check_mGpsNmeaListeners();

  @BFieldNotProcess
  ArrayMap mGpsNmeaListeners();

  @BFieldSetNotProcess
  void _set_mGpsStatusListeners(final Object value);

  @BFieldCheckNotProcess
  Field _check_mGpsStatusListeners();

  @BFieldNotProcess
  ArrayMap mGpsStatusListeners();

  @BFieldSetNotProcess
  void _set_mListeners(final Object value);

  @BFieldCheckNotProcess
  Field _check_mListeners();

  @BFieldNotProcess
  ArrayMap mListeners();
}
