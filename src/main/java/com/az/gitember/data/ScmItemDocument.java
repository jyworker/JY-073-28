package com.az.gitember.data;

import com.az.gitember.service.ExtensionMap;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.sax.BodyContentHandler;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class ScmItemDocument  {

    private static final long MAX_BINARY_FILE_SIZE = 10 * 1024 * 1024;
    private static final long MAX_TEXT_FILE_SIZE = 5 * 1024 * 1024;
    private static final int MAX_BODY_LENGTH = 500 * 1024;
    private static final long TIKA_PARSE_TIMEOUT_SECONDS = 30;

    private static final ExecutorService parseExecutor = Executors.newFixedThreadPool(1, r -> {
        Thread t = new Thread(r, "tika-parse-worker");
        t.setDaemon(true);
        return t;
    });

    private final String revision;
    private final String name;
    private final String body;

    public ScmItemDocument(ScmItem item)  {
        this.name = item.getShortName();
        this.revision = item.getCommitName();

        String parsedBody;
        try {
            byte[] fileContent = item.getBody(ScmItem.BODY_TYPE.COMMIT_VERSION);
            if (ExtensionMap.isTextExtension(item.getShortName())) {
                parsedBody = getContent(fileContent);
            } else {
                parsedBody = getContentMedatada(fileContent, item.getShortName());
            }
        } catch (Throwable t) {
            parsedBody = "";
        }
        this.body = parsedBody;
    }

    public ScmItemDocument(String revision, String name) {
        this.revision = revision;
        this.name = name;
        this.body = null;
    }

    public String getRevision() {
        return revision;
    }

    public String getName() {
        return name;
    }

    public String getBody() {
        return body;
    }

    private String getContentMedatada(byte[] fileContent, String fileName) {
        if (fileContent == null || fileContent.length == 0) {
            return "";
        }
        if (fileContent.length > MAX_BINARY_FILE_SIZE) {
            return "";
        }

        Callable<String> parseTask = () -> {
            AutoDetectParser parser = new AutoDetectParser();
            BodyContentHandler handler = new BodyContentHandler(-1);
            Metadata metadata = new Metadata();
            try (InputStream stream = new ByteArrayInputStream(fileContent)) {
                parser.parse(stream, handler, metadata);
                if ("text/plain".equalsIgnoreCase(metadata.get("Content-Type"))) {
                    return getContent(fileContent);
                } else {
                    String result = handler.toString() + "\n" + metadata.toString();
                    if (result.length() > MAX_BODY_LENGTH) {
                        result = result.substring(0, MAX_BODY_LENGTH);
                    }
                    return result;
                }
            }
        };

        Future<String> future = parseExecutor.submit(parseTask);
        try {
            return future.get(TIKA_PARSE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            return "";
        } catch (Throwable t) {
            future.cancel(true);
            return "";
        }
    }

    private String getContent(byte[] fileContent) {
        if (fileContent == null || fileContent.length == 0) {
            return "";
        }
        if (fileContent.length > MAX_TEXT_FILE_SIZE) {
            return new String(fileContent, 0, (int) MAX_TEXT_FILE_SIZE);
        }
        String body = new String(fileContent);
        if (body.length() > MAX_BODY_LENGTH) {
            body = body.substring(0, MAX_BODY_LENGTH);
        }
        return body;
    }

    @Override
    public String toString() {
        return "ScmItemDocument{" +
                "revision='" + revision + '\'' +
                ", name='" + name + '\'' +
                '}';
    }
}
