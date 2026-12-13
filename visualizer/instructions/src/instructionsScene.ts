// The three.js side of the packing instructions: one scene of a container, drawn once per panel, each at its own step.

import * as THREE from "three";
import { OrbitControls } from "three/examples/jsm/controls/OrbitControls";
import { ContainerInstructions, Product } from "./instructions";
import { PictureFit, fitPicture } from "./pictureFit";

/** A distinct colour per product: hues a golden angle apart. */
export function getProductColor(product : Product) : string {
    return `hsl(${Math.round((product.index * 137.508) % 360)}, 70%, 58%)`;
}

/** The colour of a box which was placed in an earlier picture: the product's, pale. */
export function getPlacedColor(product : Product) : string {
    return `hsl(${Math.round((product.index * 137.508) % 360)}, 25%, 88%)`;
}

/** What a panel shows: the steps from first to last (numbers from 1) as new, those before them as placed, none after. */
export interface Panel {
    /** The part of the page which the picture fills. */
    element : HTMLElement;
    /** The text of the picture, in a corner of it: the figure is drawn beside it. */
    text? : HTMLElement | null;
    firstStep : number;
    lastStep : number;
    /**
     * Whether the boxes around the box of the step (firstStep) are moved away from it, each with an arrow to where it
     * is, so that the box and what it rests on and against show.
     */
    explode? : boolean;
}

interface ProductMaterials {
    box : THREE.Material;
    placedBox : THREE.Material;
    label : THREE.Material;
    placedLabel : THREE.Material;
    aspect : number;
    /** The picture of the product, when it has one: shown once it is read. */
    picture? : THREE.MeshBasicMaterial;
    placedPicture? : THREE.MeshBasicMaterial;
    /** Width by height of the picture, once it is read. */
    pictureAspect? : number;
    /** The name of the vendor of the product, when it has one. */
    vendor? : THREE.Material;
    placedVendor? : THREE.Material;
    vendorAspect? : number;
}

/** A face of a box: the product's code on it, and its picture if it has one. */
interface Face {
    width : number;
    height : number;
    /** The middle of the face, lifted off it. */
    center : THREE.Vector3;
    label : THREE.Mesh;
    picture? : THREE.Mesh;
    /** The name of the vendor, along the bottom of the face. */
    vendor? : THREE.Mesh;
}

interface StepObjects {
    number : number;
    mesh : THREE.Mesh;
    edges : THREE.LineSegments;
    faces : Array<Face>;
    materials : ProductMaterials;
    /** Where the box is. */
    home : THREE.Vector3;
    /** Half its size. */
    half : THREE.Vector3;
}

/** A panel's picture: the part of the window which it fills. */
interface Picture {
    panel : Panel;
    left : number;
    top : number;
    width : number;
    height : number;
}

const UP = new THREE.Vector3(0, 1, 0);

/** Whether an address can be read as a picture: of the web, or one which holds the picture itself. */
export function isPictureAddress(address : string | undefined) : boolean {
    return /^(https?:\/\/|data:image\/)/i.test(address ?? "");
}

/**
 * Lay out a face: without a picture the code as large as fits; with one the picture as large as fits, and the code small
 * in the upper left corner.
 */
function layoutFace(face : Face, materials : ProductMaterials) {
    const label = face.label;
    label.position.copy(face.center);
    // the name of the vendor along the bottom of the face, and the rest above it
    var strip = 0;
    if(face.vendor && materials.vendorAspect) {
        const height = Math.min(0.16 * face.height, 0.9 * face.width / materials.vendorAspect);
        face.vendor.scale.set(height * materials.vendorAspect, height, 1);
        face.vendor.position.copy(face.center);
        face.vendor.translateY(-face.height / 2 + height / 2 + 0.03 * face.height);
        strip = height + 0.03 * face.height;
    }
    if(face.picture && materials.pictureAspect) {
        const pictureHeight = Math.min(0.86 * (face.height - strip), 0.86 * face.width / materials.pictureAspect);
        face.picture.scale.set(pictureHeight * materials.pictureAspect, pictureHeight, 1);
        face.picture.position.copy(face.center);
        face.picture.translateY(strip / 2);
        face.picture.visible = true;

        const height = Math.min(0.34 * Math.min(face.width, face.height), 0.5 * face.width / materials.aspect);
        const width = height * materials.aspect;
        label.scale.set(width, height, 1);
        // along the face, which is the label's own x and y
        label.translateX(-face.width / 2 + width / 2 + 0.04 * face.width);
        label.translateY(face.height / 2 - height / 2 - 0.04 * face.height);
        // in front of the picture
        label.translateZ(face.center.length() * 1e-3);
    } else {
        if(face.picture) {
            face.picture.visible = false;
        }
        const height = Math.min(0.6 * (face.height - strip), 0.8 * face.width / materials.aspect);
        label.scale.set(height * materials.aspect, height, 1);
        label.translateY(strip / 2);
    }
}

const FOV = 35;
const BACKGROUND = 0xffffff;

/**
 * A text as a texture, black on nothing, or on a white plate, so that it reads on a picture; and its width by its height.
 */
function newTextTexture(code : string, plate : boolean) : { texture : THREE.Texture, aspect : number } {
    const height = 128;
    const font = "bold 104px sans-serif";
    const canvas = document.createElement("canvas");
    var context = canvas.getContext("2d")!;
    context.font = font;
    canvas.width = Math.ceil(context.measureText(code).width) + (plate ? 48 : 16);
    canvas.height = height;
    // the size reset the context
    context = canvas.getContext("2d")!;
    context.font = font;
    context.textAlign = "center";
    context.textBaseline = "middle";
    if(plate) {
        context.fillStyle = "#ffffff";
        context.fillRect(0, 0, canvas.width, height);
        context.strokeStyle = "#000000";
        context.lineWidth = 8;
        context.strokeRect(4, 4, canvas.width - 8, height - 8);
    }
    context.fillStyle = "#000000";
    context.fillText(code, canvas.width / 2, height / 2 + 6);
    const texture = new THREE.CanvasTexture(canvas);
    texture.colorSpace = THREE.SRGBColorSpace;
    texture.anisotropy = 4;
    return { texture, aspect: canvas.width / height };
}

export class InstructionsScene {

    renderer : THREE.WebGLRenderer;
    scene : THREE.Scene;
    camera : THREE.PerspectiveCamera;
    controls : OrbitControls;

    private content : THREE.Group | null = null;
    private steps : Array<StepObjects> = [];
    private disposables : Array<{ dispose : () => void }> = [];
    private radius = 1;
    /** The corners of the load: what a picture is fitted to. */
    private corners : Array<THREE.Vector3> = [];
    /** The corners of the load with the boxes moved away from the box of a step, for a picture which shows that. */
    private explodedCorners : Array<THREE.Vector3> = [];
    /** The step whose surroundings are moved away, its arrows, and how far each box is moved (by step number); 0 for none. */
    private exploded = 0;
    private arrows : THREE.Group | null = null;
    private offsets = new Map<number, THREE.Vector3>();
    private largest = 1;
    private arrowMaterial = new THREE.MeshBasicMaterial({ color: 0x222222 });
    private raycaster = new THREE.Raycaster();
    /** How much larger than fitted the pictures are drawn: 1, or more after the wheel. */
    private zoom = 1;
    private crop = new THREE.Matrix4();
    private projected = new THREE.Vector3();
    private fittedAspect = 0;
    private panels : Array<Panel> = [];
    private frame = 0;

    private edgeMaterial = new THREE.LineBasicMaterial({ color: 0x111111 });
    private placedEdgeMaterial = new THREE.LineBasicMaterial({ color: 0xb0b0b0 });
    private labelGeometry = new THREE.PlaneGeometry(1, 1);

    constructor(canvas : HTMLCanvasElement) {
        // the drawing buffer is kept, so that a page can be saved as an image
        this.renderer = new THREE.WebGLRenderer({ canvas, antialias: true, preserveDrawingBuffer: true });
        this.renderer.setPixelRatio(window.devicePixelRatio || 1);
        this.renderer.setClearColor(BACKGROUND);

        this.scene = new THREE.Scene();
        this.scene.add(new THREE.AmbientLight(0xffffff, 2.2));
        // from above and from the two sides which the camera starts at, each side with its own light, so that the faces differ
        const key = new THREE.DirectionalLight(0xffffff, 1.4);
        key.position.set(0.4, 1, 0.8);
        this.scene.add(key);
        const fill = new THREE.DirectionalLight(0xffffff, 0.5);
        fill.position.set(1, 0.3, -0.2);
        this.scene.add(fill);

        this.camera = new THREE.PerspectiveCamera(FOV, 1, 0.1, 100000);
        this.camera.position.set(1, 0.8, 1);
        this.controls = new OrbitControls(this.camera, canvas);
        // the pictures are fitted to the container whichever way it is turned (see fitPicture): the wheel makes them
        // larger than that, about their middle
        this.controls.enableZoom = false;
        this.controls.enablePan = false;
        this.controls.addEventListener("change", () => this.requestRender());
        canvas.addEventListener("wheel", this.onWheel, { passive: false });
    }

    private onWheel = (event : WheelEvent) => {
        event.preventDefault();
        this.zoom = Math.max(1, Math.min(10, this.zoom * Math.exp(-event.deltaY * 0.0015)));
        this.requestRender();
    };

    /**
     * Where the load goes in a picture: as large as fits beside the text of the picture (see pictureFit.ts), from the
     * corners of the load as seen from the camera.
     */
    private measure(corners : Array<THREE.Vector3>, picture : Picture) : PictureFit | undefined {
        this.camera.updateMatrixWorld();
        const points : Array<[number, number]> = [];
        for(const corner of corners) {
            this.projected.copy(corner).project(this.camera);
            points.push([(this.projected.x + 1) / 2 * picture.width, (1 - this.projected.y) / 2 * picture.height]);
        }
        var avoid = undefined;
        const text = picture.panel.text;
        if(text) {
            const rect = text.getBoundingClientRect();
            if(rect.width > 0 && rect.height > 0) {
                const pad = 6;
                avoid = { left: rect.left - picture.left - pad, top: rect.top - picture.top - pad, right: rect.right - picture.left + pad, bottom: rect.bottom - picture.top + pad };
            }
        }
        return fitPicture(points, picture.width, picture.height, avoid);
    }

    /**
     * Enlarge and move the projection, so that the load is drawn where it fits (see measure) at a scale. The camera
     * stays where it is, so the perspective is the same. The wheel enlarges it further, about the middle of the picture.
     */
    private applyFit(fit : PictureFit, scale : number, picture : Picture) {
        // from the picture's points (y down) to the projection's (-1 to 1, y up)
        const toX = (x : number) => 2 * x / picture.width - 1;
        const toY = (y : number) => 1 - 2 * y / picture.height;
        const moveX = toX(fit.x) - scale * toX(fit.fromX);
        const moveY = toY(fit.y) - scale * toY(fit.fromY);
        const zoom = this.zoom;
        this.crop.set(
            zoom * scale, 0, 0, zoom * moveX,
            0, zoom * scale, 0, zoom * moveY,
            0, 0, 1, 0,
            0, 0, 0, 1);
        this.camera.projectionMatrix.premultiply(this.crop);
        this.camera.projectionMatrixInverse.copy(this.camera.projectionMatrix).invert();
    }

    /**
     * Show a container: its boxes, all hidden until a panel shows them.
     *
     * Three.js x is the container's y, three.js y is its z (up) and three.js z is its x, as in the viewer.
     */
    setContainer(instructions : ContainerInstructions | undefined) {
        if(this.content) {
            this.scene.remove(this.content);
            for(const disposable of this.disposables) {
                disposable.dispose();
            }
            this.disposables = [];
            this.steps = [];
            this.content = null;
            this.clearExplosion();
        }
        if(!instructions) {
            this.requestRender();
            return;
        }
        const container = instructions.container;
        const content = new THREE.Group();
        const size = new THREE.Vector3(container.loadDy, container.loadDz, container.loadDx);
        const center = size.clone().multiplyScalar(0.5);
        const largest = Math.max(size.x, size.y, size.z);
        // the labels are this far out of their faces
        const lift = largest * 0.002;

        const containerGeometry = this.keep(new THREE.BoxGeometry(size.x, size.y, size.z));
        const containerEdges = new THREE.LineSegments(this.keep(new THREE.EdgesGeometry(containerGeometry)), this.keep(new THREE.LineBasicMaterial({ color: 0x555555 })));
        containerEdges.position.copy(center);
        content.add(containerEdges);

        const floor = new THREE.Mesh(this.keep(new THREE.PlaneGeometry(size.x, size.z)), this.keep(new THREE.MeshBasicMaterial({ color: 0xf0f0f0, side: THREE.DoubleSide })));
        floor.rotation.x = -Math.PI / 2;
        floor.position.set(center.x, -lift, center.z);
        content.add(floor);

        for(const obstacle of container.obstacles) {
            const geometry = this.keep(new THREE.BoxGeometry(obstacle.dy, obstacle.dz, obstacle.dx));
            const mesh = new THREE.Mesh(geometry, this.keep(new THREE.MeshLambertMaterial({ color: 0x777777 })));
            mesh.position.set(obstacle.y + obstacle.dy / 2, obstacle.z + obstacle.dz / 2, obstacle.x + obstacle.dx / 2);
            mesh.add(new THREE.LineSegments(this.keep(new THREE.EdgesGeometry(geometry)), this.edgeMaterial));
            content.add(mesh);
        }

        const materials = new Map<Product, ProductMaterials>();
        for(const step of instructions.steps) {
            var productMaterials = materials.get(step.product);
            if(!productMaterials) {
                const hasPicture = isPictureAddress(step.product.image);
                const code = newTextTexture(step.product.code, hasPicture);
                this.keep(code.texture);
                // pushed back in depth, so that the edges and the labels on the faces are drawn over them
                const offset = { polygonOffset: true, polygonOffsetFactor: 1, polygonOffsetUnits: 1 };
                productMaterials = {
                    box: this.keep(new THREE.MeshLambertMaterial({ color: new THREE.Color(getProductColor(step.product)), ...offset })),
                    placedBox: this.keep(new THREE.MeshLambertMaterial({ color: new THREE.Color(getPlacedColor(step.product)), ...offset })),
                    label: this.keep(new THREE.MeshBasicMaterial({ map: code.texture, transparent: true, depthWrite: false })),
                    placedLabel: this.keep(new THREE.MeshBasicMaterial({ map: code.texture, transparent: true, depthWrite: false, opacity: 0.3 })),
                    aspect: code.aspect,
                };
                if(step.product.vendor) {
                    const vendor = newTextTexture(step.product.vendor, true);
                    this.keep(vendor.texture);
                    productMaterials.vendor = this.keep(new THREE.MeshBasicMaterial({ map: vendor.texture, transparent: true, depthWrite: false }));
                    productMaterials.placedVendor = this.keep(new THREE.MeshBasicMaterial({ map: vendor.texture, transparent: true, depthWrite: false, opacity: 0.3 }));
                    productMaterials.vendorAspect = vendor.aspect;
                }
                materials.set(step.product, productMaterials);
                if(hasPicture) {
                    this.loadPicture(step.product, productMaterials, content);
                }
            }

            const placement = step.placement;
            const box = placement.stackable;
            const sx = box.dy;
            const sy = box.dz;
            const sz = box.dx;
            const geometry = this.keep(new THREE.BoxGeometry(sx, sy, sz));
            const mesh = new THREE.Mesh(geometry, productMaterials.box);
            mesh.position.set(placement.y + sx / 2, placement.z + sy / 2, placement.x + sz / 2);
            const edges = new THREE.LineSegments(this.keep(new THREE.EdgesGeometry(geometry)), this.edgeMaterial);
            mesh.add(edges);

            // the code on the top and the four sides, and the picture of the product once it is read
            const faces : Array<Face> = [];
            const addFace = (width : number, height : number, center : THREE.Vector3, rotate : (object : THREE.Object3D) => void) => {
                const label = new THREE.Mesh(this.labelGeometry, productMaterials!.label);
                rotate(label);
                label.renderOrder = 2;
                mesh.add(label);
                const face : Face = { width, height, center, label };
                if(productMaterials!.picture) {
                    const picture = new THREE.Mesh(this.labelGeometry, productMaterials!.picture);
                    picture.position.copy(center);
                    rotate(picture);
                    picture.renderOrder = 1;
                    picture.visible = false;
                    mesh.add(picture);
                    face.picture = picture;
                }
                if(productMaterials!.vendor) {
                    const vendor = new THREE.Mesh(this.labelGeometry, productMaterials!.vendor);
                    rotate(vendor);
                    vendor.renderOrder = 2;
                    mesh.add(vendor);
                    face.vendor = vendor;
                }
                layoutFace(face, productMaterials!);
                faces.push(face);
            };
            addFace(sx, sy, new THREE.Vector3(0, 0, sz / 2 + lift), () => {});
            addFace(sx, sy, new THREE.Vector3(0, 0, -sz / 2 - lift), object => { object.rotation.y = Math.PI; });
            addFace(sz, sy, new THREE.Vector3(sx / 2 + lift, 0, 0), object => { object.rotation.y = Math.PI / 2; });
            addFace(sz, sy, new THREE.Vector3(-sx / 2 - lift, 0, 0), object => { object.rotation.y = -Math.PI / 2; });
            addFace(sx, sz, new THREE.Vector3(0, sy / 2 + lift, 0), object => { object.rotation.x = -Math.PI / 2; });

            content.add(mesh);
            this.steps.push({ number: step.number, mesh, edges, faces, materials: productMaterials, home: mesh.position.clone(), half: new THREE.Vector3(sx / 2, sy / 2, sz / 2) });
        }

        this.scene.add(content);
        this.content = content;
        this.radius = size.length() / 2;
        // the pictures are fitted to the load when it is all in, from the corner where it starts: the same in every
        // picture, and without the part of the container which stays empty (its edges run on out of the picture)
        const load = new THREE.Vector3();
        for(const step of instructions.steps) {
            const placement = step.placement;
            load.max(new THREE.Vector3(placement.y + placement.stackable.dy, placement.z + placement.stackable.dz, placement.x + placement.stackable.dx));
        }
        for(const obstacle of container.obstacles) {
            load.max(new THREE.Vector3(obstacle.y + obstacle.dy, obstacle.z + obstacle.dz, obstacle.x + obstacle.dx));
        }
        if(load.x === 0 || load.y === 0 || load.z === 0) {
            load.copy(size);
        }
        this.largest = Math.max(load.x, load.y, load.z);
        this.corners = [];
        for(var corner = 0; corner < 8; corner++) {
            this.corners.push(new THREE.Vector3((corner & 1) ? load.x : 0, (corner & 2) ? load.y : 0, (corner & 4) ? load.z : 0));
        }
        this.controls.target.copy(center);
        this.fittedAspect = 0;
        this.requestRender();
    }

    /**
     * Read the picture of a product for its boxes. It is asked for without credentials, and its server must allow that
     * it is used from another site (as the image servers of web shops do); if it cannot be read, the boxes keep their code.
     */
    private loadPicture(product : Product, materials : ProductMaterials, content : THREE.Group) {
        materials.picture = this.keep(new THREE.MeshBasicMaterial({ transparent: true, depthWrite: false }));
        materials.placedPicture = this.keep(new THREE.MeshBasicMaterial({ transparent: true, depthWrite: false, opacity: 0.3 }));
        const loader = new THREE.TextureLoader();
        loader.setCrossOrigin("anonymous");
        loader.load(product.image!, texture => {
            if(this.content !== content) {
                // another container is shown by now
                texture.dispose();
                return;
            }
            this.keep(texture);
            texture.colorSpace = THREE.SRGBColorSpace;
            texture.anisotropy = 4;
            materials.picture!.map = texture;
            materials.picture!.needsUpdate = true;
            materials.placedPicture!.map = texture;
            materials.placedPicture!.needsUpdate = true;
            const image = texture.image as { width : number, height : number };
            materials.pictureAspect = image.width > 0 && image.height > 0 ? image.width / image.height : 1;
            for(const step of this.steps) {
                if(step.materials === materials) {
                    step.faces.forEach(face => layoutFace(face, materials));
                }
            }
            this.requestRender();
        }, undefined, () => {
            console.warn("Cannot read the picture of " + product.code + ": " + product.image);
        });
    }

    private keep<T extends { dispose : () => void }>(object : T) : T {
        this.disposables.push(object);
        return object;
    }

    /** Move the camera, in the direction it is in, to where the whole container shows in a panel of an aspect. */
    fit(aspect : number) {
        const vertical = THREE.MathUtils.degToRad(FOV);
        const horizontal = 2 * Math.atan(Math.tan(vertical / 2) * aspect);
        const distance = this.radius / Math.sin(Math.min(vertical, horizontal) / 2);
        const direction = this.camera.position.clone().sub(this.controls.target);
        if(direction.lengthSq() === 0) {
            direction.set(1, 0.8, 1);
        }
        this.camera.position.copy(this.controls.target).add(direction.normalize().multiplyScalar(distance));
        this.camera.near = Math.max(distance / 1000, 0.01);
        this.camera.far = distance * 100;
        this.fittedAspect = aspect;
        this.controls.update();
    }

    /** The view from where the camera starts: above, from the end of the container at its largest x (where a door is). */
    resetView() {
        this.camera.position.copy(this.controls.target).add(new THREE.Vector3(0.75, 0.7, 1));
        this.fittedAspect = 0;
        this.zoom = 1;
        this.requestRender();
    }

    setPanels(panels : Array<Panel>) {
        this.panels = panels;
        this.requestRender();
    }

    requestRender() {
        if(this.frame === 0) {
            this.frame = requestAnimationFrame(() => {
                this.frame = 0;
                this.render();
            });
        }
    }

    private clearExplosion() {
        if(this.arrows) {
            this.arrows.traverse(object => {
                if(object instanceof THREE.Mesh) {
                    object.geometry.dispose();
                }
            });
            this.arrows.removeFromParent();
            this.arrows = null;
        }
        this.offsets.clear();
        this.exploded = 0;
    }

    /**
     * Move the boxes which are there before a step away from its box: each to the side or sides of the box which it is
     * on, and up if it is above it. The boxes below it stay, as that is what the box is put on. The boxes which touch
     * the box get an arrow, from where they are drawn to where they are.
     */
    private explode(number : number) {
        if(this.exploded === number) {
            return;
        }
        this.clearExplosion();
        const focus = this.steps.find(step => step.number === number);
        if(!focus || !this.content) {
            return;
        }
        this.exploded = number;
        const gap = Math.max(0.7 * Math.max(focus.half.x, focus.half.y, focus.half.z) * 2, 0.15 * this.largest);
        const arrows = new THREE.Group();
        // the picture is fitted to the boxes as they are drawn, not to the corner of the container
        const bounds = new THREE.Box3();
        const epsilon = 1e-6 * this.largest;
        for(const step of this.steps) {
            if(step.number > number) {
                continue;
            }
            const offset = new THREE.Vector3();
            var touches = false;
            if(step !== focus && step.home.y + step.half.y > focus.home.y - focus.half.y + epsilon) {
                // not below the box
                var apart = 0;
                for(const axis of ["x", "y", "z"] as const) {
                    const distance = step.home[axis] - focus.home[axis];
                    const reach = step.half[axis] + focus.half[axis];
                    if(Math.abs(distance) >= reach - epsilon) {
                        offset[axis] = Math.sign(distance) * gap;
                        apart++;
                        touches = touches || Math.abs(distance) <= reach + epsilon;
                    }
                }
                // touching over a face, not only at an edge or a corner
                touches = touches && apart === 1;
            }
            this.offsets.set(step.number, offset);
            const center = step.home.clone().add(offset);
            bounds.expandByPoint(center.clone().sub(step.half));
            bounds.expandByPoint(center.clone().add(step.half));

            if(touches) {
                // from the face of the box which is towards where it is, over the gap
                const direction = offset.clone().normalize().negate();
                const start = center.clone();
                for(const axis of ["x", "y", "z"] as const) {
                    start[axis] += direction[axis] * step.half[axis];
                }
                arrows.add(this.newArrow(start, direction, gap * 0.9));
            }
        }
        this.explodedCorners = [];
        for(var corner = 0; corner < 8; corner++) {
            this.explodedCorners.push(new THREE.Vector3((corner & 1) ? bounds.max.x : bounds.min.x, (corner & 2) ? bounds.max.y : bounds.min.y, (corner & 4) ? bounds.max.z : bounds.min.z));
        }
        arrows.visible = false;
        this.content.add(arrows);
        this.arrows = arrows;
    }

    private newArrow(start : THREE.Vector3, direction : THREE.Vector3, length : number) : THREE.Object3D {
        const radius = 0.008 * this.largest;
        const head = Math.min(0.4 * length, 6 * radius);
        const arrow = new THREE.Group();
        const shaft = new THREE.Mesh(new THREE.CylinderGeometry(radius, radius, length - head, 12), this.arrowMaterial);
        shaft.position.y = (length - head) / 2;
        arrow.add(shaft);
        const tip = new THREE.Mesh(new THREE.ConeGeometry(2.5 * radius, head, 16), this.arrowMaterial);
        tip.position.y = length - head / 2;
        arrow.add(tip);
        arrow.position.copy(start);
        arrow.quaternion.setFromUnitVectors(UP, direction);
        return arrow;
    }

    /** The part of the window of each panel's picture: its element. The pictures of a page are the same size. */
    private getPictures() : Array<Picture> {
        const pictures : Array<Picture> = [];
        for(const panel of this.panels) {
            const rect = panel.element.getBoundingClientRect();
            if(rect.width >= 1 && rect.height >= 1) {
                pictures.push({ panel, left: rect.left, top: rect.top, width: rect.width, height: rect.height });
            }
        }
        return pictures;
    }

    /**
     * Where the load goes in each picture, and the scale for all of them: that of the picture with the least room, so
     * that the load is as large in each picture of a page.
     */
    private measureAll(pictures : Array<Picture>) : { fits : Array<PictureFit | undefined>, scale : number } {
        var scale = Infinity;
        const fits = pictures.map(picture => {
            const exploded = this.prepare(picture.panel, picture.width / picture.height);
            const fit = this.measure(exploded ? this.explodedCorners : this.corners, picture);
            if(fit) {
                scale = Math.min(scale, fit.scale);
            }
            return fit;
        });
        return { fits, scale };
    }

    /**
     * Set the boxes and the camera up for the picture of a panel, without the fit of the picture.
     *
     * @return whether the boxes are moved apart
     */
    private prepare(panel : Panel, aspect : number) : boolean {
        if(panel.explode) {
            this.explode(panel.firstStep);
        }
        const exploded = panel.explode === true && this.exploded === panel.firstStep;
        if(this.arrows) {
            this.arrows.visible = exploded;
        }
        for(const step of this.steps) {
            const placed = step.number < panel.firstStep;
            step.mesh.visible = step.number <= panel.lastStep;
            step.mesh.position.copy(step.home);
            if(exploded) {
                const offset = this.offsets.get(step.number);
                if(offset) {
                    step.mesh.position.add(offset);
                }
            }
            step.mesh.material = placed ? step.materials.placedBox : step.materials.box;
            step.edges.material = placed ? this.placedEdgeMaterial : this.edgeMaterial;
            for(const face of step.faces) {
                face.label.material = placed ? step.materials.placedLabel : step.materials.label;
                if(face.picture) {
                    face.picture.material = (placed ? step.materials.placedPicture : step.materials.picture)!;
                }
                if(face.vendor) {
                    face.vendor.material = (placed ? step.materials.placedVendor : step.materials.vendor)!;
                }
            }
        }
        // one camera does for all the pictures of a page, which are the same size
        if(Math.abs(aspect - this.fittedAspect) > 0.01) {
            this.fit(aspect);
        }
        this.camera.aspect = aspect;
        this.camera.updateProjectionMatrix();
        return exploded;
    }

    /** Draw each panel into the part of the canvas which its element covers. */
    render() {
        const canvas = this.renderer.domElement;
        const width = canvas.clientWidth;
        const height = canvas.clientHeight;
        if(width === 0 || height === 0) {
            return;
        }
        const pixelRatio = this.renderer.getPixelRatio();
        if(canvas.width !== Math.floor(width * pixelRatio) || canvas.height !== Math.floor(height * pixelRatio)) {
            this.renderer.setSize(width, height, false);
        }
        this.renderer.setScissorTest(false);
        this.renderer.clear();
        this.renderer.setScissorTest(true);

        const bounds = canvas.getBoundingClientRect();
        const pictures = this.getPictures();
        const measured = this.measureAll(pictures);
        for(var i = 0; i < pictures.length; i++) {
            const picture = pictures[i];
            const fit = measured.fits[i];
            this.prepare(picture.panel, picture.width / picture.height);
            if(fit) {
                this.applyFit(fit, measured.scale, picture);
            }
            const left = picture.left - bounds.left;
            const bottom = bounds.bottom - (picture.top + picture.height);
            this.renderer.setViewport(left, bottom, picture.width, picture.height);
            this.renderer.setScissor(left, bottom, picture.width, picture.height);
            this.renderer.render(this.scene, this.camera);
        }
    }

    /**
     * The step of the box which shows at a point of the window, or undefined if there is none.
     */
    pick(clientX : number, clientY : number) : number | undefined {
        const pictures = this.getPictures();
        const measured = this.measureAll(pictures);
        for(var i = 0; i < pictures.length; i++) {
            const picture = pictures[i];
            if(clientX < picture.left || clientX > picture.left + picture.width || clientY < picture.top || clientY > picture.top + picture.height) {
                continue;
            }
            this.prepare(picture.panel, picture.width / picture.height);
            const fit = measured.fits[i];
            if(fit) {
                this.applyFit(fit, measured.scale, picture);
            }
            this.scene.updateMatrixWorld();
            const pointer = new THREE.Vector2(2 * (clientX - picture.left) / picture.width - 1, 1 - 2 * (clientY - picture.top) / picture.height);
            this.raycaster.setFromCamera(pointer, this.camera);
            const meshes = this.steps.filter(step => step.mesh.visible).map(step => step.mesh);
            const hits = this.raycaster.intersectObjects(meshes, false);
            if(hits.length > 0) {
                const hit = this.steps.find(step => step.mesh === hits[0].object);
                return hit ? hit.number : undefined;
            }
            return undefined;
        }
        return undefined;
    }

    dispose() {
        if(this.frame !== 0) {
            cancelAnimationFrame(this.frame);
        }
        this.setContainer(undefined);
        cancelAnimationFrame(this.frame);
        this.renderer.domElement.removeEventListener("wheel", this.onWheel);
        this.controls.dispose();
        this.arrowMaterial.dispose();
        this.edgeMaterial.dispose();
        this.placedEdgeMaterial.dispose();
        this.labelGeometry.dispose();
        this.renderer.dispose();
    }
}
