package app.knhub.android;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import android.content.res.Configuration;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.List;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import org.junit.Before;
import org.junit.After;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, qualifiers="w320dp-h640dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LayoutTest {
    static final String TITLE = "Introduction to Computational Methods — Final Examination and Practicals 2025";
    int checks;
    HttpServer fixture;
    @Before public void setup() throws Exception {
        fixture = HttpServer.create(new InetSocketAddress("127.0.0.1", 0),0);
        fixture.createContext("/api/", exchange -> {
            String route = exchange.getRequestURI().getPath();
            String reply = switch(route) {
                case "/api/papers" -> """
                    {"total":2,"papers":[
                    {"id":21,"title":"Data Structures and Algorithms","file_type":"pdf","subject_code":"CS 204","year":"2025","department":{"code":"CS"},"semester":4,"exam_type":"End Semester","rating_avg":4.8,"rating_count":12,"download_count":127,"status":"approved"},
                    {"id":35,"title":"Discrete Mathematics","file_type":"png","subject_code":"MA 102","year":"2024","department":{"code":"MA"},"semester":2,"exam_type":"Mid 1","rating_avg":4.6,"rating_count":7,"download_count":58,"status":"approved"}]}
                    """;
                case "/api/papers/me/bookmarks" -> "{\"papers\":[]}";
                case "/api/papers/42/rating" -> "{\"score\":4}";
                default -> "{}";
            };
            byte[] replyBytes = reply.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type","application/json");
            exchange.sendResponseHeaders(200, replyBytes.length);
            try (var stream=exchange.getResponseBody()) { stream.write(replyBytes); }
        });
        fixture.start();
    }
    @After public void stopFixture(){ fixture.stop(0); }
    void waitForViews(MainActivity a) throws Exception {
        for(int i=0; i<150; i++) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            if(!loading(a.getBody())) return;
            Thread.sleep(10);
        }
        fail("UI still loading");
    }
    boolean loading(View view) {
        if (view instanceof ProgressBar) return true;
        if (view instanceof TextView t && t.getText().toString().equals("Reload")) fail("Unexpected API error");
        if (view instanceof ViewGroup group)
            for(int i=0;i<group.getChildCount();i++) if(loading(group.getChildAt(i))) return true;
        return false;
    }
    void bounds(View v) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof EditText edit && edit.getHint() != null) {
            assertTrue("Hint clipped: " + edit.getHint(),
                edit.getPaint().measureText(edit.getHint().toString()) <= edit.getWidth()-edit.getCompoundPaddingLeft()-edit.getCompoundPaddingRight()+1);
        }
        if (v instanceof TextView && !(v instanceof EditText)) {
            TextView text = (TextView) v;
            if (text.getLayout() != null) {
                String label = text.getText().toString();
                for(int i = 0; i < text.getLineCount(); i++){
                    assertEquals(label, 0, text.getLayout().getEllipsisCount(i));
                    assertTrue(label + " overflow at line "+i+" width "+text.getLayout().getLineMax(i)+" limit "+text.getLayout().getWidth(), text.getLayout().getLineMax(i) <= text.getLayout().getWidth()+1);
                }
                assertTrue(label + " cut vertically", text.getLayout().getHeight() <= text.getHeight()-text.getCompoundPaddingTop()-text.getCompoundPaddingBottom()+1);
                checks++;
            }
        }
        if (v instanceof ViewGroup group) {
            for(int i = 0; i < group.getChildCount(); i++){
                View child = group.getChildAt(i);
                if (child.getVisibility()!=View.VISIBLE) continue;
                if (!(v instanceof HorizontalScrollView)) {
                    assertTrue(child + " outside parent " + group, child.getLeft()>=0 && child.getRight()<=v.getWidth());
                }
                bounds(child);
            }
        }
    }
    void check(MainActivity a, int w, int h, String name) throws Exception {
        waitForViews(a);
        ViewGroup view = (ViewGroup) a.getBody().getParent().getParent();
        view.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        view.layout(0,0,w,h);
        assertTrue(view.getChildAt(0).getHeight() > 80);
        bounds(view);
        String output=System.getProperty("screens");
        if(output!=null){
            Bitmap bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            view.draw(new Canvas(bitmap));
            try(FileOutputStream out=new FileOutputStream(output+"/"+name+"-"+w+".png")){
                bitmap.compress(Bitmap.CompressFormat.PNG,100,out);
            }
        }
    }
    @Test public void responsive() throws Exception {
        for (int[] spec: new int[][]{{320,640,100},{360,760,100},{320,568,170},{320,568,200},{412,892,100},{640,320,130},{768,1024,100}}) {
            int w=spec[0], h=spec[1];
            RuntimeEnvironment.setQualifiers("w"+w+"dp-h"+h+"dp-mdpi");
            RuntimeEnvironment.setFontScale(spec[2]/100f);
            ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class);
            MainActivity a=controller.get();
            Field api = MainActivity.class.getDeclaredField("api");
            api.setAccessible(true);
            api.set(a,new Api("http://127.0.0.1:"+fixture.getAddress().getPort()+"/api"));
            controller.setup();
            JSONObject paper=new JSONObject().put("id",42).put("title",TITLE).put("file_type","pdf")
              .put("subject_code","COMPUTERSCIENCE12345").put("rating_count",3).put("rating_avg",4.5)
              .put("download_count",10001).put("status","approved").put("exam_type","End Semester")
              .put("year","2024-2025").put("semester",7);
            LibraryKt.papers(a,a.getBody(),List.of(paper));
            check(a,w,h,"browse"+spec[2]);
            a.choose(Tab.Profile);
            check(a,w,h,"login"+spec[2]);
            a.getApi().setToken("local-test");
            a.setDepartments(List.of(new JSONObject().put("id",1).put("name","Department of Journalism and Mass Communication")));
            a.choose(Tab.Upload);
            check(a,w,h,"upload"+spec[2]);
            LibraryKt.details(a,paper);
            check(a,w,h,"details"+spec[2]);
            a.choose(Tab.Library);
            check(a,w,h,"saved"+spec[2]);
            controller.pause().stop().destroy();
        }
        System.out.println("Checked "+checks+" labels and buttons");
        assertTrue(checks>100);
    }
}
