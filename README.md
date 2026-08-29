
# AR Creative Studio 📱✨

An Android Augmented Reality application built with **ARCore** that allows users to interact with the real world through their device camera. Users can place **images, videos, and 3D objects** onto detected surfaces and create freehand drawings directly in AR.

## 📱 Overview

**AR Creative Studio** is an interactive AR application designed to make augmented reality creation simple and engaging.

Using the device camera and Google's ARCore technology, the application detects real-world surfaces and allows users to add different types of virtual content to their environment.

### ✨ Features

* 🖼️ **Place Images in AR**

  * Select an image and place it on detected real-world surfaces.
  * Position and interact with the image in the AR environment.

* 🎥 **Place Videos in AR**

  * Display videos on detected surfaces.
  * Play video content directly within the AR scene.

* 🧊 **Place 3D Objects**

  * Add 3D models to the real world.
  * Position and interact with virtual objects using the AR environment.

* ✏️ **AR Drawing**

  * Draw directly in augmented reality.
  * Create freehand sketches and annotations in the real world.

* 📐 **Surface Detection**

  * Detects suitable real-world surfaces using ARCore.
  * Allows virtual content to be anchored to detected surfaces.

* 📱 **Interactive AR Experience**

  * View and interact with virtual content through the device camera.
  * Combine multiple types of AR content within the same environment.

## 🛠️ Technologies Used

* **Kotlin**
* **Android Studio**
* **Google ARCore**
* **Android SDK**
* **Sceneform / AR rendering framework** *(if applicable)*
* **3D Models**
* **Camera & Media APIs**

## 🏗️ Project Structure

```text
AR-Creative-Studio/
│
├── app/
│   ├── src/
│   │   └── main/
│   │       ├── java/
│   │       ├── res/
│   │       └── AndroidManifest.xml
│   │
│   └── build.gradle
│
├── gradle/
├── build.gradle
├── settings.gradle
└── README.md
```

> The exact structure may vary depending on the Android Studio project configuration.

## 🚀 Getting Started

### Prerequisites

Before running the project, make sure you have:

* Android Studio installed
* Android SDK configured
* A physical Android device that supports **ARCore**
* USB debugging enabled on the device
* Internet connection for downloading project dependencies

AR functionality generally requires an **ARCore-supported device**.

### Installation

1. Clone the repository:

```bash
git clone https://github.com/YOUR_USERNAME/YOUR_REPOSITORY.git
```

2. Open the project in **Android Studio**.

3. Allow Android Studio to download and synchronize the required Gradle dependencies.

4. Connect an ARCore-supported Android device.

5. Enable **USB Debugging**.

6. Click **Run ▶** in Android Studio.

7. Point the camera toward a suitable real-world surface and start creating.

## 🎮 How to Use

### 1. Launch the Application

Open the application and allow the required camera permissions.

### 2. Detect a Surface

Move the device around the environment so ARCore can detect a suitable surface.

### 3. Add Content

Choose the type of content you want to add:

```text
Image
  ↓
Video
  ↓
3D Object
  ↓
Drawing
```

### 4. Place the Content

Tap on a detected surface to place the selected content into the AR environment.

### 5. Interact

Move around the environment and interact with the virtual content through the camera view.

## 🖼️ Supported AR Content

| Content       | Description                         |
| ------------- | ----------------------------------- |
| 🖼️ Images    | Place images on real-world surfaces |
| 🎥 Videos     | Display and play videos in AR       |
| 🧊 3D Objects | Place virtual 3D models             |
| ✏️ Drawings   | Draw directly in the AR environment |

## 📸 Screenshots

Add screenshots of your application here:

```text
screenshots/
├── home.png
├── image-placement.png
├── video-placement.png
├── object-placement.png
└── ar-drawing.png
```

Example:

![Home Screen](screenshots/home.png)

![AR Image Placement](screenshots/image-placement.png)

## ⚙️ Permissions

The application requires camera access for augmented reality functionality.

The required permissions may include:

```xml
<uses-permission android:name="android.permission.CAMERA" />
```

Additional permissions may be required depending on how media files are loaded or stored.

## 🔮 Future Improvements

Potential improvements include:

* [ ] Object rotation and scaling improvements
* [ ] Save and restore AR scenes
* [ ] Export AR drawings
* [ ] More 3D models
* [ ] Multiple-user AR experiences
* [ ] AR object deletion and editing
* [ ] Improved UI/UX
* [ ] Cloud storage for AR projects
* [ ] Sharing AR scenes with other users

## 🤝 Contributing

Contributions are welcome!

1. Fork the repository.
2. Create a new branch:

```bash
git checkout -b feature/new-feature
```

3. Make your changes.
4. Commit your changes:

```bash
git commit -m "Add new feature"
```

5. Push the branch:

```bash
git push origin feature/new-feature
```

6. Open a Pull Request.

## 📄 License

This project is currently intended for educational and demonstration purposes.

If you plan to distribute the application publicly, add an appropriate open-source license such as **MIT**, **Apache-2.0**, or another license that matches your project.

## 👨‍💻 Author

**Your Name**

GitHub: [@YOUR_USERNAME](https://github.com/bijayjr)

---

⭐ If you find this project interesting, consider giving it a star!
