package co.lazarus.nplal;
import android.app.Activity; import android.os.Bundle; import android.widget.TextView;
public class Home extends Activity {
    @Override protected void onCreate(Bundle b) { super.onCreate(b); TextView t = new TextView(this); t.setTextSize(30); t.setPadding(80, 200, 80, 80); t.setText("PRETEND APP " + getClass().getSimpleName() + " " + getIntent().getData()); setContentView(t); }
}
