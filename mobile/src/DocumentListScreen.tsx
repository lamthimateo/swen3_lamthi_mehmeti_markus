import { useCallback, useEffect, useState } from "react";
import {
  ActivityIndicator,
  FlatList,
  Pressable,
  RefreshControl,
  StyleSheet,
  Text,
  TextInput,
  View,
} from "react-native";
import * as DocumentPicker from "expo-document-picker";
import { listDocuments, searchDocuments, uploadDocument } from "./api";
import type { DocumentDto } from "./types";
import { colors, formatDate } from "./theme";

interface Props {
  onOpen: (id: number) => void;
}

/** Home screen: all documents (newest first, loaded page by page), a full-text search and the upload button. */
export default function DocumentListScreen({ onOpen }: Props) {
  const [documents, setDocuments] = useState<DocumentDto[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [query, setQuery] = useState("");
  const [searchResults, setSearchResults] = useState<DocumentDto[] | null>(null); // null = not searching
  const [loading, setLoading] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const loadFirstPage = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const result = await listDocuments(0);
      setDocuments(result.content);
      setPage(0);
      setTotalPages(result.totalPages);
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadFirstPage();
  }, [loadFirstPage]);

  const loadNextPage = async () => {
    if (loading || searchResults !== null || page + 1 >= totalPages) {
      return;
    }
    setLoading(true);
    try {
      const result = await listDocuments(page + 1);
      setDocuments((current) => [...current, ...result.content]);
      setPage(result.page);
      setTotalPages(result.totalPages);
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setLoading(false);
    }
  };

  const search = async () => {
    const term = query.trim();
    if (!term) {
      clearSearch();
      return;
    }
    setLoading(true);
    setError(null);
    try {
      setSearchResults(await searchDocuments(term));
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setLoading(false);
    }
  };

  const clearSearch = () => {
    setQuery("");
    setSearchResults(null);
    setError(null);
  };

  const pickAndUpload = async () => {
    const picked = await DocumentPicker.getDocumentAsync({ type: "application/pdf", copyToCacheDirectory: true });
    if (picked.canceled) {
      return;
    }
    const asset = picked.assets[0];
    if (asset.size === 0) {
      setError("The file is empty");
      return;
    }
    setUploading(true);
    setError(null);
    setNotice(null);
    try {
      const created = await uploadDocument({
        uri: asset.uri,
        name: asset.name,
        mimeType: asset.mimeType ?? "application/pdf",
      });
      setNotice(`Uploaded "${created.filename}". Text and summary appear once the workers are done.`);
      clearSearch();
      await loadFirstPage();
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setUploading(false);
    }
  };

  const shown = searchResults ?? documents;

  return (
    <View style={styles.container}>
      <View style={styles.searchRow}>
        <TextInput
          style={styles.searchInput}
          placeholder="Search in documents"
          value={query}
          onChangeText={setQuery}
          onSubmitEditing={search}
          returnKeyType="search"
          autoCapitalize="none"
          autoCorrect={false}
        />
        {searchResults !== null && (
          <Pressable onPress={clearSearch} style={styles.clearButton} accessibilityLabel="Clear search">
            <Text style={styles.clearText}>✕</Text>
          </Pressable>
        )}
      </View>

      <Pressable
        onPress={pickAndUpload}
        disabled={uploading}
        style={({ pressed }) => [styles.uploadButton, (pressed || uploading) && styles.pressed]}
      >
        {uploading ? <ActivityIndicator color="#fff" /> : <Text style={styles.uploadText}>Upload PDF</Text>}
      </Pressable>

      {error && <Text style={styles.error}>{error}</Text>}
      {notice && !error && <Text style={styles.notice}>{notice}</Text>}
      {searchResults !== null && (
        <Text style={styles.resultInfo}>
          {searchResults.length} result{searchResults.length === 1 ? "" : "s"} for "{query.trim()}"
        </Text>
      )}

      <FlatList
        data={shown}
        keyExtractor={(document) => String(document.id)}
        renderItem={({ item }) => (
          <Pressable
            onPress={() => onOpen(item.id)}
            style={({ pressed }) => [styles.row, pressed && styles.pressed]}
          >
            <Text style={styles.filename} numberOfLines={1}>
              {item.filename}
            </Text>
            <Text style={styles.meta}>
              {formatDate(item.uploadDate)}
              {item.summary ? "  ·  summary ready" : ""}
            </Text>
          </Pressable>
        )}
        onEndReached={loadNextPage}
        onEndReachedThreshold={0.5}
        refreshControl={
          <RefreshControl
            refreshing={loading && shown.length > 0}
            onRefresh={searchResults !== null ? search : loadFirstPage}
          />
        }
        ListEmptyComponent={
          loading ? (
            <ActivityIndicator style={styles.empty} />
          ) : (
            <Text style={styles.empty}>
              {searchResults !== null ? "No document contains this text." : "No documents yet. Upload one!"}
            </Text>
          )
        }
      />
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, paddingHorizontal: 16 },
  searchRow: { flexDirection: "row", alignItems: "center", marginTop: 8 },
  searchInput: {
    flex: 1,
    backgroundColor: colors.surface,
    borderColor: colors.border,
    borderWidth: 1,
    borderRadius: 8,
    paddingHorizontal: 12,
    paddingVertical: 10,
    fontSize: 16,
  },
  clearButton: { padding: 10, marginLeft: 4 },
  clearText: { fontSize: 18, color: colors.muted },
  uploadButton: {
    backgroundColor: colors.primary,
    borderRadius: 8,
    paddingVertical: 12,
    alignItems: "center",
    marginVertical: 12,
  },
  uploadText: { color: "#fff", fontSize: 16, fontWeight: "600" },
  pressed: { opacity: 0.6 },
  error: { color: colors.danger, marginBottom: 8 },
  notice: { color: colors.success, marginBottom: 8 },
  resultInfo: { color: colors.muted, marginBottom: 8 },
  row: {
    backgroundColor: colors.surface,
    borderRadius: 8,
    padding: 14,
    marginBottom: 8,
    borderColor: colors.border,
    borderWidth: 1,
  },
  filename: { fontSize: 16, fontWeight: "600", color: colors.text },
  meta: { marginTop: 4, color: colors.muted },
  empty: { textAlign: "center", marginTop: 40, color: colors.muted },
});
