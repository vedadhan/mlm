package com.ayuvexa.backend.common;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Private files in a folder. On Cloud Run the folder must be a mounted Cloud Storage bucket: the container's
 * own disk is lost at every restart. File names never come from the user.
 */
@Component
public class FileStore {

	private static final Logger log = LoggerFactory.getLogger(FileStore.class);

	private final Path root;

	FileStore(@Value("${app.files-dir}") String directory) throws IOException {
		this.root = Files.createDirectories(Path.of(directory)).toRealPath();
	}

	/** @return the key to read the file with */
	public String save(String folder, byte[] content) {
		String key = folder + "/" + UUID.randomUUID();
		try {
			Path file = root.resolve(key);
			Files.createDirectories(file.getParent());
			Files.write(file, content, StandardOpenOption.CREATE_NEW);
			return key;
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	public byte[] read(String key) {
		try {
			return Files.readAllBytes(root.resolve(key));
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	/** Used to clean up after a failed upload, so a problem here is only logged. */
	public void delete(String key) {
		try {
			Files.deleteIfExists(root.resolve(key));
		}
		catch (IOException ex) {
			log.warn("Could not delete file {}", key, ex);
		}
	}

}
