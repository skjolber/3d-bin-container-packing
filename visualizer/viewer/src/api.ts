import * as THREE from "three";
import { Color, Mesh, Object3D, Scene } from "three";
import randomColor from "randomcolor";
import { TextGeometry } from "three/examples/jsm/geometries/TextGeometry";
import { Font } from "three/examples/jsm/loaders/FontLoader";
import { getSupportedFraction } from "./colorModes";
import { describeSideDown } from "./orientation";
import { Box, Container, Point, StackPlacement, Stackable } from "./model";

const helvetiker = require( 'three/examples/fonts/droid/droid_sans_mono_regular.typeface.json');
const font = new Font( helvetiker );
// the box labels: unlit, so that they read the same from every side, and transparent (but opaque), so that they are drawn
// after the boxes (see LABEL_RENDER_ORDER) and the boxes in front of them hide them
const textMaterial = new THREE.MeshBasicMaterial( { color: 0xffffff, transparent: true, opacity: 1 } );
// draw the labels after the boxes, which are transparent too (render order 0)
const LABEL_RENDER_ORDER = 1;
// a label is at most this part of the length of the top face of its box
const LABEL_MAX_LENGTH = 0.8;
// and at most this part of its width
const LABEL_MAX_HEIGHT = 0.4;
// half a turn in the plane of a label, about its centre
const LABEL_FLIP = new THREE.Matrix4().makeRotationZ(Math.PI);
const labelReading = new THREE.Vector3();
const labelLetters = new THREE.Vector3();
const cameraRight = new THREE.Vector3();

/**
 * Turn a label half around, just before it is drawn, when it would read from right to left on the screen (or downwards,
 * when it runs straight up or down the screen), so that it reads from every side of the box.
 */
function orientLabel(label: Mesh, camera: THREE.Camera) {
    cameraRight.setFromMatrixColumn(camera.matrixWorld, 0).normalize();
    labelReading.setFromMatrixColumn(label.matrixWorld, 0).normalize();
    const along = labelReading.dot(cameraRight);
    // the letters point left when the label reads upwards
    const flip = Math.abs(along) > 1e-3 ? along < 0 : labelLetters.setFromMatrixColumn(label.matrixWorld, 1).dot(cameraRight) > 0;
    if (flip) {
        // the world matrix is computed again for every frame
        label.matrixWorld.multiply(LABEL_FLIP);
    }
}

/**
 * Add a box's label: its name, flat on the top face of the box and centred on it, along the longer side of the face
 * and as large as fits in the face, so that the labels of neighbouring boxes do not overlap. Boxes above the box hide
 * the label, so that the labels of stacked boxes do not overlap either. It turns to read from left to right (see orientLabel).
 *
 * Three.js x is the box's y, three.js y is its z (up) and three.js z is its x.
 */
function addLabel(box: Mesh, name: string, dx: number, dy: number, dz: number) {
    const geometry = new TextGeometry(name, {
        font: font,
        size: 1,
        depth: 0,
        curveSegments: 4,
        bevelEnabled: false
    });
    geometry.computeBoundingBox();
    const bounds = geometry.boundingBox!;
    const textLength = bounds.max.x - bounds.min.x;
    const textHeight = bounds.max.y - bounds.min.y;
    if (!(textLength > 0 && textHeight > 0)) {
        // only spaces
        geometry.dispose();
        return;
    }
    geometry.center();

    const alongX = dx >= dy;
    const length = alongX ? dx : dy;
    const width = alongX ? dy : dx;

    const label = new THREE.Mesh(geometry, textMaterial);
    label.scale.setScalar(Math.min(length * LABEL_MAX_LENGTH / textLength, width * LABEL_MAX_HEIGHT / textHeight));
    // the text reads along its x axis, its letters point along its y axis, and it faces along its z axis (up)
    const reading = alongX ? new THREE.Vector3(0, 0, 1) : new THREE.Vector3(-1, 0, 0);
    const letters = alongX ? new THREE.Vector3(1, 0, 0) : new THREE.Vector3(0, 0, 1);
    label.setRotationFromMatrix(new THREE.Matrix4().makeBasis(reading, letters, new THREE.Vector3(0, 1, 0)));
    // on the top face (whose depth the box's polygon offset pushes back)
    label.position.set(0, dz / 2, 0);
    label.renderOrder = LABEL_RENDER_ORDER;
    label.userData = { type: "label" };
    // hovering and clicking go to the box
    label.raycast = () => {};
    label.onBeforeRender = (renderer, scene, camera) => orientLabel(label, camera);
    box.add(label);
}

// Container styling constants
const CONTAINER_BOX_COLOR = 0x888888;
const CONTAINER_BOX_OPACITY = 0.15;
const CONTAINER_EDGE_COLOR = 0x444444;
const INVALID_EDGE_COLOR = 0xff3333;

export class ContainerControls {

    parent : Object3D;
    child : Object3D;
    container : Container;

    constructor(parent : Object3D, child : Object3D, container : Container) {
        this.parent = parent;
        this.child = child;
        this.container = container;
    }
}

export interface ColorScheme {
    getPoint(point : Point) : Color;
    getStackable(stackable : Stackable) : Color;
    getColorScheme(container : Container) : ColorScheme;
}

export class RandomColorScheme implements ColorScheme {
    getPoint(point : Point) : Color {
        return new Color(randomColor());
    }
    getStackable(stackable : Stackable) : Color {
        return new Color(randomColor());
    }
    getColorScheme(container : Container) : ColorScheme {
        return this;
    }

}

export class MemoryColorScheme implements ColorScheme {

    delegate : ColorScheme;
    map : Map<string, Color>;

    constructor(delegate : ColorScheme) {
        this.delegate = delegate;
        this.map = new Map();
    }

    getStackable(stackable : Stackable) : Color {
        if(!stackable.id) {
            // use random
            return this.delegate.getStackable(stackable);
        }
        // use same as before, for the
        var color = this.map.get(stackable.id);
        if(!color) {
            color = this.delegate.getStackable(stackable);
            this.map.set(stackable.id, color);
        }
        return color;
    }

    getColorScheme(container : Container) : ColorScheme {
        return this;
    }
    
    getPoint(point : Point) : Color {
        // use same as before, for the
        var id = point.x + "x"+point.y + "x" + point.z + " " + point.dx+"x" + point.dy + "x" + point.dz;
        var color = this.map.get(id);
        if(!color) {
            color = this.delegate.getPoint(point);
            this.map.set(id, color);
        }
        return color;
    }

}

export class StackableRenderer {

    add(parent: Object3D, colorScheme : ColorScheme, stackPlacement : StackPlacement, x: number, y:number, z: number): Object3D | undefined {

        var stackable = stackPlacement.stackable;
        
        if(stackable instanceof Container) {
            var containerStackable : Container = stackable;

            var color = colorScheme.getStackable(containerStackable);
            
            // Create a group for the container (will hold transparent box + edges)
            var containerGroup = new THREE.Group();
            
            // Create transparent box mesh for container volume
            var containerBoxMaterial = new THREE.MeshPhongMaterial({
                color: CONTAINER_BOX_COLOR,
                opacity: CONTAINER_BOX_OPACITY,
                transparent: true,
                depthWrite: false
            });
            var containerBoxGeometry = new THREE.BoxGeometry(containerStackable.dy, containerStackable.dz, containerStackable.dx);
            var containerBox = new THREE.Mesh(containerBoxGeometry, containerBoxMaterial);
            containerBox.userData = { type: "container" };
            
            // Create edges for container
            var containerEdgesGeometry = new THREE.EdgesGeometry(containerBoxGeometry);
            var containerEdgesMaterial = new THREE.LineBasicMaterial({ color: CONTAINER_EDGE_COLOR });
            var containerEdges = new THREE.LineSegments(containerEdgesGeometry, containerEdgesMaterial);
            containerEdges.userData = { type: "container" };
            
            // Add both to container group
            containerGroup.add(containerBox);
            containerGroup.add(containerEdges);
            
            // Create load area edges (lighter color)
            var containerLoadGeometry = new THREE.EdgesGeometry(new THREE.BoxGeometry(containerStackable.loadDy, containerStackable.loadDz, containerStackable.loadDx));
            var containerLoadMaterial = new THREE.LineBasicMaterial({ color: color });
            var containerLoad = new THREE.LineSegments(containerLoadGeometry, containerLoadMaterial);

            containerGroup.position.x = stackPlacement.y + containerStackable.dy / 2 + x;
            containerGroup.position.y = stackPlacement.z + containerStackable.dz / 2 + y;
            containerGroup.position.z = stackPlacement.x + containerStackable.dx / 2 + z;

            var offsetX = - containerStackable.dy / 2;
            var offsetY = - containerStackable.dz / 2;
            var offsetZ = - containerStackable.dx / 2;

            console.log("Add container " + containerStackable.name + " size " + containerStackable.dx + "x" + containerStackable.dy + "x" + containerStackable.dz + " with load " + containerStackable.loadDx + "x" + containerStackable.loadDy + "x" + containerStackable.loadDz + " at " + stackPlacement.x + "x" + stackPlacement.y + "x" + stackPlacement.z) ;

            containerGroup.name = containerStackable.name;
            containerGroup.userData = {
                step: 0,
                type: "container",
                source: containerStackable,
                id: containerStackable.id
            };
            
            containerLoad.name = containerStackable.name;
            containerLoad.userData = {
                step: 0,
                type: "containerLoad",
                offsetX : offsetX,
                offsetY : offsetY,
                offsetZ : offsetZ
            };

            parent.add(containerGroup);
            containerGroup.add(containerLoad);

            for (const o of containerStackable.obstacles) {
                // boxes which are already in the container: dark grey
                var obstacleGeometry = new THREE.BoxGeometry(o.dy, o.dz, o.dx);
                var obstacle = new THREE.Mesh(obstacleGeometry, new THREE.MeshStandardMaterial({ color: 0x555555, opacity: 0.8, transparent: true }));
                obstacle.position.set(o.y + o.dy / 2 + offsetX, o.z + o.dz / 2 + offsetY, o.x + o.dx / 2 + offsetZ);
                obstacle.add(new THREE.LineSegments(new THREE.EdgesGeometry(obstacleGeometry), new THREE.LineBasicMaterial({ color: 0x222222 })));
                obstacle.userData = { type: "obstacle" };
                containerLoad.add(obstacle);
            }

            if(containerStackable.access === "FRONT" || containerStackable.access === "TOP") {
                // the opening: a translucent orange plane on the door (x = dx) or top face of the load space
                var front = containerStackable.access === "FRONT";
                var openingGeometry = front
                    ? new THREE.PlaneGeometry(containerStackable.loadDy, containerStackable.loadDz)
                    : new THREE.PlaneGeometry(containerStackable.loadDy, containerStackable.loadDx);
                var opening = new THREE.Mesh(openingGeometry, new THREE.MeshBasicMaterial({ color: 0xffa726, opacity: 0.25, transparent: true, side: THREE.DoubleSide, depthWrite: false }));
                if(front) {
                    // three.js z is the container x axis
                    opening.position.set(0, 0, containerStackable.loadDx / 2);
                } else {
                    opening.rotation.x = Math.PI / 2;
                    opening.position.set(0, containerStackable.loadDz / 2, 0);
                }
                opening.userData = { type: "opening" };
                containerLoad.add(opening);
            }

            if(containerStackable.centerOfGravity) {
                // centre of gravity of the load: a small white sphere
                var cog = containerStackable.centerOfGravity;
                var radius = Math.max(containerStackable.dx, containerStackable.dy, containerStackable.dz) / 80;
                var cogMesh = new THREE.Mesh(new THREE.SphereGeometry(radius, 16, 12), new THREE.MeshStandardMaterial({ color: 0xffffff, emissive: 0x444444 }));
                cogMesh.position.set(cog.y + offsetX, cog.z + offsetY, cog.x + offsetZ);
                cogMesh.userData = { type: "cog" };
                containerLoad.add(cogMesh);
            }

            var nextColorScheme = colorScheme.getColorScheme(containerStackable);
            for (let s of containerStackable.stack.placements) {
                this.add(containerLoad, nextColorScheme, s, offsetX, offsetY, offsetZ);
            }

            return containerGroup;
        } else if(stackable instanceof Box) {
            var boxStackable : Box = stackable;

            console.log("Add box " + boxStackable.name + " size " + boxStackable.dx + "x" + boxStackable.dy + "x" + boxStackable.dz + " at " + stackPlacement.x + "x" + stackPlacement.y + "x" + stackPlacement.z);

            var sColor = colorScheme.getStackable(boxStackable);

            var material = new THREE.MeshStandardMaterial({
                color: sColor,
                opacity: 0.7,
                metalness: 0.2,
                roughness: 1,
                transparent: true,
                polygonOffset: true,
                polygonOffsetFactor: 1,
                polygonOffsetUnits: 1
            });
            material.color.convertSRGBToLinear();
            var geometry = new THREE.BoxGeometry(boxStackable.dy, boxStackable.dz, boxStackable.dx);
            var box = new THREE.Mesh(geometry, material);

            box.name = boxStackable.name;

            box.position.x = stackPlacement.y + boxStackable.dy / 2 + x;
            box.position.y = stackPlacement.z + boxStackable.dz / 2 + y;
            box.position.z = stackPlacement.x + boxStackable.dx / 2 + z;

            // Store metadata for picking
            box.userData = {
                step: boxStackable.step,
                type: "box",
                source: stackPlacement,
                // the box item colour, restored when switching back from another colour mode
                baseColor: material.color.clone(),
                box: {
                    reasons: stackPlacement.reasons.map(reason => reason.message),
                    supportedPercent: Math.round(getSupportedFraction(stackPlacement) * 100),
                    loadWeight: stackPlacement.loadWeight,
                    id: boxStackable.id,
                    name: boxStackable.name,
                    dimensions: {
                        dx: boxStackable.dx,
                        dy: boxStackable.dy,
                        dz: boxStackable.dz
                    },
                    location: {
                        x: stackPlacement.x,
                        y: stackPlacement.y,
                        z: stackPlacement.z
                    },
                    step: boxStackable.step,
                    boxItemKey: boxStackable.boxItemKey,
                    weight: boxStackable.weight,
                    maxLoadWeight: boxStackable.maxLoadWeight,
                    maxLoadPressure: boxStackable.maxLoadPressure,
                    maxLoadBoxCount: boxStackable.maxLoadBoxCount,
                    maxLoadIdenticalOnly: boxStackable.maxLoadIdenticalOnly,
                    containerPriority: boxStackable.containerPriority,
                    extractionOrder: boxStackable.extractionOrder,
                    placed: describeSideDown(boxStackable.sidesDown),
                }
            };
    
            if(boxStackable.name) {
                addLabel(box, boxStackable.name, boxStackable.dx, boxStackable.dy, boxStackable.dz);
            }

            if(stackPlacement.reasons.length > 0) {
                // invalid placement: red outline
                var invalidEdges = new THREE.LineSegments(new THREE.EdgesGeometry(geometry), new THREE.LineBasicMaterial({ color: INVALID_EDGE_COLOR }));
                invalidEdges.userData = { type: "invalid" };
                box.add(invalidEdges);
            }

            parent.add(box);

            return box;
        }
        return undefined;
    }
    
    removePoints(container: Object3D) {
		  var children = container.children;
	      for(var j = 0; j < children.length; j++) {
	        var userData = children[j].userData;
	        
	        if(userData.type == "containerLoad") {
				var containerLoad = children[j];
				var containerLoadChildren = containerLoad.children;
				
				for (var i = containerLoadChildren.length - 1; i >= 0; i--) {
					var child = containerLoadChildren[i];
					var userData = child.userData;
					
	    		    if(userData.type == "point") {
						containerLoad.remove(child);
					}
				}
			}
	      }
	}
	
	addPoints(container: Object3D, colorScheme : ColorScheme, stepNumber: number, pointNumber: number) {
		
		var children = container.children;
	      for(var j = 0; j < children.length; j++) {
	        var userData = children[j].userData;
	        
	        if(userData.type == "containerLoad") {
				var containerLoad = children[j];
				var containerLoadChildren = containerLoad.children;
				
				for(var i = 0; i < containerLoadChildren.length; i++) { 
					var child = containerLoadChildren[i];

					var containerLoadChildUserData = child.userData;
					
	    		    if(containerLoadChildUserData.type == "box" && containerLoadChildUserData.step == stepNumber - 1) {


                        for (var k = 0; k < containerLoadChildUserData.source.points.length; k++) {
                            var p = containerLoadChildUserData.source.points[k]
                            if(pointNumber == -1 || pointNumber == k) {
                                
                                var color = colorScheme.getPoint(p);
                                
                                var pointMaterial = new THREE.LineBasicMaterial({ color: color});
                                pointMaterial.color.convertSRGBToLinear();
                                var containerGeometry = new THREE.EdgesGeometry(new THREE.BoxGeometry(p.dy, p.dz, p.dx));
                                var pp = new THREE.LineSegments(containerGeometry, pointMaterial);
                
                                pp.position.x = p.y + p.dy / 2 + userData.offsetX;
                                pp.position.y = p.z + p.dz / 2 + userData.offsetY;
                                pp.position.z = p.x + p.dx / 2 + userData.offsetZ;
                
                                pp.userData = {
                                    type: "point"
                                };
                                
                                pp.visible = true;
                    
                                containerLoad.add(pp);
                            }
			            }
						break;
					}
				}
			}
	      }

	}
}    
