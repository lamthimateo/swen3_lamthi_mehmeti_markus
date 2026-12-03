import { useCallback, useEffect, useState } from "react";
import { ActivityIndicator, Alert, Pressable, ScrollView, StyleSheet, Text, View } from "react-native";
import { deleteDocument, getDocument, getDocumentLabels } from "./api";
import type { DocumentDto, DocumentLabelDto } from "./types";
import { colors, formatDate } from "./theme";

interface Props {
  id: number;
  onBack: () => void;
}

/** One document: its AI summary, its labels and the delete action. */
export default function DocumentDetailScreen({ id, onBack }: Props) {
  const [document, setDocument] = useState<DocumentDto | null>(null);
  const [labels, setLabels] = useState<DocumentLabelDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [loaded, loadedLabels] = await Promise.all([getDocument(id), getDocumentLabels(id)]);
      setDocument(loaded);
      setLabels(loadedLabels);
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => {
    load();
  }, [load]);

  const confirmDelete = () => {
    Alert.alert("Delete document?", document?.filename, [
      { text: "Cancel", style: "cancel" },
      {
        text: "Delete",
        style: "destructive",
        onPress: async () => {
          try {
            await deleteDocument(id);
            onBack();
          } catch (e) {
            setError((e as Error).message);
          }
        },
      },
    ]);
  };

  if (loading && !document) {
    return <ActivityIndicator style={styles.centered} />;
  }

  return (
    <ScrollView contentContainerStyle={styles.container}>
      <Pressable onPress={onBack} style={styles.back}>
        <Text style={styles.backText}>‹ Documents</Text>
      </Pressable>

      {error && <Text style={styles.error}>{error}</Text>}

      {document && (
        <>
          <Text style={styles.title}>{document.filename}</Text>
          <Text style={styles.meta}>Uploaded {formatDate(document.uploadDate)}</Text>

          <View style={styles.card}>
            <Text style={styles.cardTitle}>Summary</Text>
            {document.summary ? (
              <Text style={styles.body}>{document.summary}</Text>
            ) : (
              <Text style={styles.muted}>
                Not generated yet. The workers still have to read and summarize the document.
              </Text>
            )}
            <Pressable onPress={load} style={styles.refresh}>
              <Text style={styles.link}>{loading ? "Refreshing..." : "Refresh"}</Text>
            </Pressable>
          </View>

          <View style={styles.card}>
            <Text style={styles.cardTitle}>Labels</Text>
            {labels.length === 0 ? (
              <Text style={styles.muted}>No labels</Text>
            ) : (
              <View style={styles.labels}>
                {labels.map((link) => (
                  <Text key={link.id} style={styles.label}>
                    {link.label.name} ({link.weight})
                  </Text>
                ))}
              </View>
            )}
          </View>

          <Pressable
            onPress={confirmDelete}
            style={({ pressed }) => [styles.deleteButton, pressed && styles.pressed]}
          >
            <Text style={styles.deleteText}>Delete document</Text>
          </Pressable>
        </>
      )}
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  centered: { flex: 1, justifyContent: "center" },
  container: { padding: 16 },
  back: { paddingVertical: 8 },
  backText: { color: colors.primary, fontSize: 16 },
  error: { color: colors.danger, marginVertical: 8 },
  title: { fontSize: 22, fontWeight: "700", color: colors.text, marginTop: 8 },
  meta: { color: colors.muted, marginTop: 4, marginBottom: 16 },
  card: {
    backgroundColor: colors.surface,
    borderColor: colors.border,
    borderWidth: 1,
    borderRadius: 8,
    padding: 14,
    marginBottom: 12,
  },
  cardTitle: { fontSize: 13, fontWeight: "700", color: colors.muted, textTransform: "uppercase", marginBottom: 8 },
  body: { fontSize: 16, lineHeight: 22, color: colors.text },
  muted: { color: colors.muted },
  refresh: { marginTop: 10, alignSelf: "flex-start" },
  link: { color: colors.primary },
  labels: { flexDirection: "row", flexWrap: "wrap" },
  label: {
    backgroundColor: "#e0e7ff",
    color: "#3730a3",
    borderRadius: 12,
    paddingHorizontal: 10,
    paddingVertical: 4,
    marginRight: 6,
    marginBottom: 6,
    overflow: "hidden",
  },
  deleteButton: { backgroundColor: colors.danger, borderRadius: 8, paddingVertical: 12, alignItems: "center", marginTop: 8 },
  deleteText: { color: "#fff", fontSize: 16, fontWeight: "600" },
  pressed: { opacity: 0.6 },
});
