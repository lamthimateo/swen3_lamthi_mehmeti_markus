import { useEffect, useState } from "react";
import { BackHandler, StyleSheet, Text } from "react-native";
import { StatusBar } from "expo-status-bar";
import { SafeAreaProvider, SafeAreaView } from "react-native-safe-area-context";
import DocumentListScreen from "./src/DocumentListScreen";
import DocumentDetailScreen from "./src/DocumentDetailScreen";
import { colors } from "./src/theme";

// Two screens only, so a state variable is enough instead of a navigation library.
export default function App() {
  const [openId, setOpenId] = useState<number | null>(null);

  // Android back button: from a document back to the list
  useEffect(() => {
    const subscription = BackHandler.addEventListener("hardwareBackPress", () => {
      if (openId !== null) {
        setOpenId(null);
        return true;
      }
      return false;
    });
    return () => subscription.remove();
  }, [openId]);

  return (
    <SafeAreaProvider>
      <SafeAreaView style={styles.root}>
        <StatusBar style="dark" />
        <Text style={styles.header}>SWEN3 Documents</Text>
        {openId === null ? (
          <DocumentListScreen onOpen={setOpenId} />
        ) : (
          <DocumentDetailScreen id={openId} onBack={() => setOpenId(null)} />
        )}
      </SafeAreaView>
    </SafeAreaProvider>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1, backgroundColor: colors.background },
  header: { fontSize: 20, fontWeight: "700", color: colors.text, paddingHorizontal: 16, paddingVertical: 10 },
});
