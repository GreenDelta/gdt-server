package org.openlca.gdt.server;

import com.google.gson.JsonPrimitive;
import io.javalin.http.Context;
import org.openlca.commons.Strings;
import org.openlca.core.database.FileStore;
import org.openlca.core.database.IDatabase;
import org.openlca.core.model.Source;
import org.openlca.core.model.Version;
import org.openlca.core.services.JsonDataService;
import org.openlca.jsonld.Json;
import org.openlca.util.Dirs;

import java.io.File;
import java.nio.file.Files;
import java.util.Base64;

class DataService {

	private final IDatabase db;
	private final JsonDataService service;

	DataService(IDatabase db) {
		this.db = db;
		this.service = new JsonDataService(db);
	}

	void getDescriptors(Context ctx) {
		var type = DataRequest.resolveType(ctx);
		if (type == null)
			return;
		var resp = service.getDescriptors(type);
		Http.respond(ctx, resp);
	}

	void get(Context ctx) {
		var ref = DataRequest.resolveEntity(ctx);
		if (ref == null)
			return;
		var resp = service.get(ref.type(), ref.id());
		Http.respond(ctx, resp);
	}

	void getAll(Context ctx) {
		var type = DataRequest.resolveType(ctx);
		if (type == null)
			return;
		var resp = service.getAll(type);
		Http.respond(ctx, resp);
	}

	void getForName(Context ctx) {
		var type = DataRequest.resolveType(ctx);
		if (type == null)
			return;
		var name = ctx.pathParam("name");
		if (Strings.isBlank(name)) {
			Http.sendBadRequest(ctx, "no name provided");
			return;
		}
		var resp = service.getForName(type, name);
		Http.respond(ctx, resp);
	}

	void getDescriptor(Context ctx) {
		var ref = DataRequest.resolveEntity(ctx);
		if (ref == null)
			return;
		var resp = service.getDescriptor(ref.type(), ref.id());
		Http.respond(ctx, resp);
	}

	void put(Context ctx) {
		var type = DataRequest.resolveType(ctx);
		if (type == null)
			return;
		var json = Http.readBodyOf(ctx);
		if (json == null)
			return;
		if (!json.isJsonObject()) {
			Http.sendBadRequest(ctx, "not an object provided");
			return;
		}
		var resp = service.put(type, json.getAsJsonObject());
		Http.respond(ctx, resp);
	}

	void createSystem(Context ctx) {
		var json = Http.readBodyOf(ctx);
		if (json == null)
			return;
		if (!json.isJsonObject()) {
			Http.sendBadRequest(ctx, "not an object provided");
			return;
		}
		var obj = json.getAsJsonObject();
		var processId = Json.getRefId(obj, "process");
		var config = Json.getObject(obj, "config");
		var rsp = service.createProductSystem(processId, config);
		Http.respond(ctx, rsp);
	}

	/**
	 * Stores a file in the file storage of the database and links it to a
	 * source. The content of the file is Base64 encoded in the request.
	 */
	void putSourceFile(Context ctx) {
		var json = Http.readBodyOf(ctx);
		if (json == null)
			return;
		if (!json.isJsonObject()) {
			Http.sendBadRequest(ctx, "not an object provided");
			return;
		}
		var obj = json.getAsJsonObject();

		// get the source
		var sourceId = Json.getRefId(obj, "source");
		if (Strings.isBlank(sourceId)) {
			Http.sendBadRequest(ctx, "no valid reference to a source provided");
			return;
		}
		var source = db.get(Source.class, sourceId);
		if (source == null) {
			Http.sendNotFound(ctx, "the source does not exist: " + sourceId);
			return;
		}

		// get the file information
		var fileObj = Json.getObject(obj, "file");
		if (fileObj == null) {
			Http.sendBadRequest(ctx, "no file information provided");
			return;
		}
		var fileName = Json.getString(fileObj, "name");
		var content = Json.getString(fileObj, "content");
		if (Strings.isBlank(fileName) || Strings.isBlank(content)) {
			Http.sendBadRequest(ctx, "file name or content is missing");
			return;
		}
		if (!isPlainFileName(source.refId)) {
			// the ID is the name of the folder in which the file is stored
			Http.sendBadRequest(ctx,
				"the ID of the source is not valid as folder name: " + source.refId);
			return;
		}
		if (!isPlainFileName(fileName)) {
			Http.sendBadRequest(ctx, "not a valid file name: " + fileName);
			return;
		}
		byte[] bytes;
		try {
			bytes = Base64.getDecoder().decode(content);
		} catch (IllegalArgumentException e) {
			Http.sendBadRequest(ctx, "the file content is not Base64 encoded");
			return;
		}

		// store the file and link it to the source
		var store = FileStore.of(db);
		if (store.isError()) {
			Http.sendServerError(ctx,
				"failed to access the file storage of the database: " + store.error());
			return;
		}
		try {
			var dir = store.value().getFolder(source);
			Dirs.createIfAbsent(dir);
			Files.write(new File(dir, fileName).toPath(), bytes);
			source.externalFile = fileName;
			Version.incUpdate(source);
			db.update(source);
		} catch (Exception e) {
			Http.sendServerError(ctx, "failed to store the file: " + e.getMessage());
			return;
		}
		Http.sendOk(ctx, new JsonPrimitive("ok"));
	}

	/**
	 * Files must be only written into the folder of the respective source. Thus,
	 * the names of these files and folders are not allowed to contain path
	 * elements.
	 */
	static boolean isPlainFileName(String name) {
		return !name.equals(".")
			&& !name.equals("..")
			&& name.chars().noneMatch(
				c -> c == '/' || c == '\\' || c == ':' || Character.isISOControl(c));
	}

	void delete(Context ctx) {
		var ref = DataRequest.resolveEntity(ctx);
		if (ref == null)
			return;
		var resp = service.delete(ref.type(), ref.id());
		Http.respond(ctx, resp);
	}

	void getParameters(Context ctx) {
		var ref = DataRequest.resolveEntity(ctx);
		if (ref == null)
			return;
		var resp = service.getParametersOf(ref.type(), ref.id());
		Http.respond(ctx, resp);
	}

	void getUsage(Context ctx) {
		var ref = DataRequest.resolveEntity(ctx);
		if (ref == null)
			return;
		var resp = service.getUsageOf(ref.type(), ref.id());
		Http.respond(ctx, resp);
	}

	void getProviders(Context ctx) {
		var resp = service.getProviders();
		Http.respond(ctx, resp);
	}

	void getProvidersOfFlow(Context ctx) {
		var id = DataRequest.resolveId(ctx);
		if (id == null)
			return;
		var resp = service.getProvidersOfFlow(id);
		Http.respond(ctx, resp);
	}
}
