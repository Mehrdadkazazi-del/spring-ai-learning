package com.fiat.spring_ai_learning.etl;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.fiat.spring_ai_learning.etl.DocumentEtlDtos.UploadRequest;
import org.springframework.ai.document.Document;
import org.springframework.ai.document.DocumentReader;
import org.springframework.ai.reader.TextReader;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.web.server.ResponseStatusException;

@Service
class DocumentEtlService {

    private static final int MAX_FILE_BYTES = 2 * 1024 * 1024;
    private static final int MAX_EXTRACTED_CHARS = 2 * 1024 * 1024;
    private static final int MAX_PDF_PAGES = 100;
    private static final int MAX_CHUNKS = 100;

    private final ObjectProvider<VectorStore> vectorStores;
    private final TokenTextSplitter splitter;
    private final int chunkSize;

    DocumentEtlService(ObjectProvider<VectorStore> vectorStores,
            @Value("${fiat.etl.chunk-size:256}") int chunkSize) {
        Assert.isTrue(chunkSize >= 1 && chunkSize <= 1024, "fiat.etl.chunk-size must be between 1 and 1024.");
        this.vectorStores = vectorStores;
        this.chunkSize = chunkSize;
        this.splitter = TokenTextSplitter.builder()
                .withChunkSize(chunkSize)
                .withMinChunkLengthToEmbed(0)
                // A nonblank remainder beyond this cap is returned as an extra chunk, which we reject.
                .withMaxNumChunks(MAX_CHUNKS)
                .build();
    }

    int ingest(UploadRequest request) {
        List<Document> chunks = prepareChunks(request);
        VectorStore store = vectorStores.getIfUnique();
        if (store == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No vector store is available. Enable the Lesson 8 embedding profile and configure its provider.");
        }

        try {
            store.add(chunks);
        }
        catch (DataAccessResourceFailureException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The vector store is unavailable.");
        }
        return chunks.size();
    }

    List<Document> prepareChunks(UploadRequest request) {
        var file = request.file();
        if (file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Upload a non-empty file.");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "The file must be at most 2 MB.");
        }

        String fileName = fileName(file.getOriginalFilename());
        String extension = fileName.toLowerCase(Locale.ROOT);
        if (!extension.endsWith(".txt") && !extension.endsWith(".pdf")) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Upload a UTF-8 TXT or text-based PDF file.");
        }

        try (var stream = file.getInputStream()) {
            byte[] bytes = stream.readNBytes(MAX_FILE_BYTES + 1);
            if (bytes.length > MAX_FILE_BYTES) {
                throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "The file must be at most 2 MB.");
            }
            List<Document> documents = extract(bytes, fileName, extension.endsWith(".pdf"));
            if (documents.stream().mapToLong(document -> document.getText().length()).sum() > MAX_EXTRACTED_CHARS) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "The extracted text is too large.");
            }

            // The final field can contain line breaks. All preceding fields use a fixed format or a single line.
            String revisionId = stableId("lesson09\n" + UUID.nameUUIDFromBytes(bytes) + "\n"
                    + chunkSize + "\n" + fileName + "\n" + request.sourceId());
            return transform(documents, request, fileName, revisionId);
        }
        catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The uploaded file could not be read.");
        }
    }

    private List<Document> extract(byte[] bytes, String fileName, boolean pdf) throws IOException {
        if (pdf) {
            String header = new String(bytes, 0, Math.min(5, bytes.length), StandardCharsets.US_ASCII);
            String tail = new String(bytes, Math.max(0, bytes.length - 1024), Math.min(1024, bytes.length),
                    StandardCharsets.ISO_8859_1);
            if (!header.equals("%PDF-") || !tail.stripTrailing().endsWith("%%EOF")) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The upload is not a complete PDF.");
            }

            try (var reader = new UploadedPdfReader(uploadResource(bytes, fileName))) {
                if (reader.pageCount() > MAX_PDF_PAGES) {
                    throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                            "The PDF must have at most " + MAX_PDF_PAGES + " pages.");
                }
                return reader.read();
            }
            catch (RuntimeException exception) {
                if (exception instanceof ResponseStatusException statusException) {
                    throw statusException;
                }
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The PDF is corrupt or cannot be read.");
            }
        }

        String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        if (text.startsWith("%PDF-")
                || text.chars().anyMatch(c -> Character.isISOControl(c) && c != '\t' && c != '\n' && c != '\r')) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The TXT file must contain plain UTF-8 text.");
        }
        DocumentReader reader = new TextReader(uploadResource(text.getBytes(StandardCharsets.UTF_8), fileName));
        return reader.read();
    }

    private List<Document> transform(List<Document> documents, UploadRequest request, String fileName, String revisionId) {
        var chunks = new ArrayList<Document>();
        for (int documentIndex = 0; documentIndex < documents.size(); documentIndex++) {
            Document document = documents.get(documentIndex);
            if (document.getText().isBlank()) {
                continue;
            }

            Document parent = document.mutate().id(revisionId + "-" + documentIndex).build();
            List<Document> split = splitter.split(parent);
            if (split.size() + chunks.size() > MAX_CHUNKS) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                        "The document generates more than " + MAX_CHUNKS + " chunks.");
            }
            for (Document chunk : split) {
                int chunkIndex = chunks.size();
                chunks.add(chunk.mutate().id(stableId(revisionId + ":" + chunkIndex))
                        .metadata("sourceId", request.sourceId())
                        .metadata("fileName", fileName)
                        .metadata("category", request.category())
                        .metadata("chunkIndex", chunkIndex)
                        .build());
            }
        }
        if (chunks.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The file contains no extractable text.");
        }
        return chunks;
    }

    private static Resource uploadResource(byte[] bytes, String fileName) {
        return new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return fileName;
            }
        };
    }

    private static String fileName(String originalName) {
        if (originalName == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A filename is required.");
        }
        String name = originalName.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        if (name.isBlank() || name.length() > 255 || name.chars().anyMatch(Character::isISOControl)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The filename is invalid.");
        }
        return name;
    }

    private static String stableId(String identity) {
        return UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8)).toString();
    }

    private static final class UploadedPdfReader extends PagePdfDocumentReader implements AutoCloseable {

        UploadedPdfReader(Resource resource) {
            super(resource);
        }

        int pageCount() {
            return document.getNumberOfPages();
        }

        @Override
        public void close() throws IOException {
            document.close();
        }
    }
}
