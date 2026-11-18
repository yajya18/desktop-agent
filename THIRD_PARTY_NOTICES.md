# Third Party Notices

This application uses the following third-party software:

### Jackson
* **Version**: 2.17.2 (jackson-databind, jackson-core, jackson-annotations)
* **License**: Apache License 2.0
* **Project**: https://github.com/FasterXML/jackson

### JNativeHook
* **Version**: 2.2.2
* **License**: GNU Lesser General Public License (LGPL) v3.0
* **Project**: https://github.com/kwhat/jnativehook
* **Note**: Because it is licensed under the LGPL v3.0, you are permitted to modify and dynamically link a different version of this library with the application. The library is included as a separate JAR in the `lib` folder. The LGPL-3.0 and GPL-3.0 licenses are included in the `licenses/` directory.

### JNA (Java Native Access) & JNA Platform
* **Version**: 5.14.0
* **License**: Apache License 2.0 (Dual-licensed under LGPL v2.1 and Apache License 2.0, we elect Apache License 2.0).
* **Project**: https://github.com/java-native-access/jna

### FlatLaf
* **Version**: 3.5.1
* **License**: Apache License 2.0
* **Project**: https://github.com/JFormDesigner/FlatLaf
* **Note**: Swing look and feel used as the base of the desktop UI. Bundled inside `desktop-agent.jar`.

### JUnit 5
* **Version**: 5.10.3 (jupiter-api, jupiter-engine)
* **License**: Eclipse Public License (EPL) v2.0
* **Project**: https://junit.org/junit5/
* **Note**: Used for testing only. Not included in the final packaged distribution.

### Ollama & Local Models
* **Ollama**: Ollama is an external, open-source program installed independently by the user (from https://ollama.com). Neither Ollama itself nor any model files are bundled or distributed with Desktop Agent.
* **Model Licenses**: Each model pulled through Ollama (for example via `ollama pull`) is subject to its own creator's license and usage terms. Users are responsible for reviewing and adhering to the licenses of any local models they choose to download and run.
