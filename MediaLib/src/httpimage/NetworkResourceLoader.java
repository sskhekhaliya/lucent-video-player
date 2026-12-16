//  Copyright 2012 Zonghai Li. All rights reserved.
//
//  Redistribution and use in binary and source forms, with or without modification,
//  are permitted for any project, commercial or otherwise, provided that the
//  following conditions are met:
//  
//  Redistributions in binary form must display the copyright notice in the About
//  view, website, and/or documentation.
//  
//  Redistributions of source code must retain the copyright notice, this list of
//  conditions, and the following disclaimer.
//
//  THIS SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED,
//  INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A
//  PARTICULAR PURPOSE AND NONINFRINGEMENT OF THIRD PARTY RIGHTS. IN NO EVENT SHALL THE
//  AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
//  WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN
//  CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THIS SOFTWARE.

package httpimage;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;

import android.net.Uri;
import android.util.Log;

import com.archos.mediascraper.LucentDns;

import okhttp3.OkHttpClient;
import okhttp3.Request;

/**
 * Resource loader using OkHttpClient with custom DoH DNS support. Supports HTTP and HTTPS requests.
 * 
 * @author zonghai@gmail.com
 */
public class NetworkResourceLoader {
    public static final String TAG = "NetworkResourceLoader";
    public static final boolean DEBUG = false;

    private static final OkHttpClient sHttpClient = new OkHttpClient.Builder()
            .dns(LucentDns.getInstance())
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build();

    public static class Response implements AutoCloseable {
        private final okhttp3.Response mResponse;
        private final InputStream mInputStream;

        public Response(okhttp3.Response response) throws IOException {
            mResponse = response;
            if (!response.isSuccessful()) {
                response.close();
                throw new IOException("HTTP error code: " + response.code());
            }
            if (response.body() != null) {
                mInputStream = response.body().byteStream();
            } else {
                mInputStream = null;
            }
        }

        public String getContentType() {
            return mResponse.header("Content-Type");
        }

        public String getContentEncoding() {
            return mResponse.header("Content-Encoding");
        }

        public long getContentLength() {
            if (mResponse.body() != null) {
                return mResponse.body().contentLength();
            }
            return 0;
        }

        public InputStream getInputStream() {
            return mInputStream;
        }

        @Override
        public void close() {
            if (mInputStream != null) {
                try {
                    mInputStream.close();
                } catch (IOException ignored) {}
            }
            if (mResponse != null) {
                mResponse.close();
            }
        }
    }

    public Response load(Uri uri) throws IOException {
        if (DEBUG) Log.d(TAG, "Requesting: " + uri);
        Request request = new Request.Builder()
                .url(uri.toString())
                .header("User-Agent", "Lucent-Android-Player")
                .header("Accept-Encoding", "gzip")
                .build();
        okhttp3.Response response = sHttpClient.newCall(request).execute();
        return new Response(response);
    }
}
