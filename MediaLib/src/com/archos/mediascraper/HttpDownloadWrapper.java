// Copyright 2017 Archos SA
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//      http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

package com.archos.mediascraper;

import androidx.annotation.Nullable;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class HttpDownloadWrapper implements Closeable {
    private static final Logger log = LoggerFactory.getLogger(HttpDownloadWrapper.class);

    private static volatile OkHttpClient sHttpClient;

    private static OkHttpClient getHttpClient() {
        if (sHttpClient == null) {
            synchronized (HttpDownloadWrapper.class) {
                if (sHttpClient == null) {
                    sHttpClient = new OkHttpClient.Builder()
                            .dns(LucentDns.getInstance())
                            .connectTimeout(20, TimeUnit.SECONDS)
                            .readTimeout(40, TimeUnit.SECONDS)
                            .followRedirects(true)
                            .followSslRedirects(true)
                            .build();
                }
            }
        }
        return sHttpClient;
    }

    private Response mResponse;
    private ResponseBody mResponseBody;
    private final String mUrl;

    public HttpDownloadWrapper(final String url, final boolean useGzip) {
        mUrl = url;
    }

    public InputStream getInputStream(@Nullable Map<String, String> extraHeaders) throws IOException {
        if (log.isDebugEnabled()) log.debug("getInputStream: Downloading [{}]", mUrl);

        if (mResponse != null) {
            throw new IllegalStateException("getInputStream: Cannot call getInputStream more than once.");
        }

        Request.Builder requestBuilder = new Request.Builder().url(mUrl);
        if (extraHeaders != null) {
            for (Entry<String, String> header : extraHeaders.entrySet()) {
                requestBuilder.addHeader(header.getKey(), header.getValue());
            }
        }

        mResponse = getHttpClient().newCall(requestBuilder.build()).execute();
        if (!mResponse.isSuccessful()) {
            int code = mResponse.code();
            close();
            throw new IOException("HttpDownloadWrapper: unexpected response code " + code + " for " + mUrl);
        }

        mResponseBody = mResponse.body();
        if (mResponseBody == null) {
            close();
            throw new IOException("HttpDownloadWrapper: null response body for " + mUrl);
        }

        return mResponseBody.byteStream();
    }

    @Override
    public void close() throws IOException {
        if (mResponseBody != null) {
            try {
                mResponseBody.close();
            } catch (Exception ignored) {}
            mResponseBody = null;
        }
        if (mResponse != null) {
            try {
                mResponse.close();
            } catch (Exception ignored) {}
            mResponse = null;
        }
    }

    public static final void closeSilently(final Closeable in) {
        if (in == null) return;
        try {
            in.close();
        } catch (final IOException e) {
            // silence
        }
    }
}
