
package com.dom.waitmonitor.jaxb;

import javax.xml.bind.annotation.XmlAccessType;
import javax.xml.bind.annotation.XmlAccessorType;
import javax.xml.bind.annotation.XmlElement;
import javax.xml.bind.annotation.XmlRootElement;
import javax.xml.bind.annotation.XmlSchemaType;
import javax.xml.bind.annotation.XmlType;
import javax.xml.bind.annotation.adapters.CollapsedStringAdapter;
import javax.xml.bind.annotation.adapters.XmlJavaTypeAdapter;


/**
 * <p>Java class for anonymous complex type.
 *
 * <p>The following schema fragment specifies the expected content contained within this class.
 *
 * <pre>
 * &lt;complexType&gt;
 *   &lt;complexContent&gt;
 *     &lt;restriction base="{http://www.w3.org/2001/XMLSchema}anyType"&gt;
 *       &lt;all&gt;
 *         &lt;element name="ConnectString" type="{http://www.w3.org/2001/XMLSchema}string"/&gt;
 *         &lt;element name="DisplayName" type="{http://www.dominicgiles.com/waitmonitor}DisplayNameType"/&gt;
 *         &lt;element name="Username" type="{http://www.w3.org/2001/XMLSchema}string"/&gt;
 *         &lt;element name="Password" type="{http://www.w3.org/2001/XMLSchema}string"/&gt;
 *         &lt;element name="Position" type="{http://www.w3.org/2001/XMLSchema}string" minOccurs="0"/&gt;
 *         &lt;element name="Comment" type="{http://www.w3.org/2001/XMLSchema}string" minOccurs="0"/&gt;
 *         &lt;element name="ActiveSessionHistory" type="{http://www.dominicgiles.com/waitmonitor}ActiveSessionHistoryType" minOccurs="0"/&gt;
 *         &lt;element name="CredentialsLocation" type="{http://www.w3.org/2001/XMLSchema}string" minOccurs="0"/&gt;
 *       &lt;/all&gt;
 *     &lt;/restriction&gt;
 *   &lt;/complexContent&gt;
 * &lt;/complexType&gt;
 * </pre>
 *
 *
 */
@XmlAccessorType(XmlAccessType.FIELD)
@XmlType(name = "", propOrder = {

})
@XmlRootElement(name = "MonitoredDatabase")
public class MonitoredDatabase {

    @XmlElement(name = "ConnectString", required = true)
    protected String connectString;
    @XmlElement(name = "DisplayName", required = true)
    @XmlJavaTypeAdapter(CollapsedStringAdapter.class)
    @XmlSchemaType(name = "token")
    protected String displayName;
    @XmlElement(name = "Username", required = true)
    protected String username;
    @XmlElement(name = "Password", required = true)
    protected String password;
    @XmlElement(name = "Position")
    protected String position;
    @XmlElement(name = "Comment")
    protected String comment;
    @XmlElement(name = "ActiveSessionHistory")
    protected ActiveSessionHistoryType activeSessionHistory;
    @XmlElement(name = "CredentialsLocation")
    protected String credentialsLocation;

    /**
     * Gets the value of the connectString property.
     *
     * @return
     *     possible object is
     *     {@link String }
     *
     */
    public String getConnectString() {
        return connectString;
    }

    /**
     * Sets the value of the connectString property.
     *
     * @param value
     *     allowed object is
     *     {@link String }
     *
     */
    public void setConnectString(String value) {
        this.connectString = value;
    }

    /**
     * Gets the value of the displayName property.
     *
     * @return
     *     possible object is
     *     {@link String }
     *
     */
    public String getDisplayName() {
        return displayName;
    }

    /**
     * Sets the value of the displayName property.
     *
     * @param value
     *     allowed object is
     *     {@link String }
     *
     */
    public void setDisplayName(String value) {
        this.displayName = value;
    }

    /**
     * Gets the value of the username property.
     *
     * @return
     *     possible object is
     *     {@link String }
     *
     */
    public String getUsername() {
        return username;
    }

    /**
     * Sets the value of the username property.
     *
     * @param value
     *     allowed object is
     *     {@link String }
     *
     */
    public void setUsername(String value) {
        this.username = value;
    }

    /**
     * Gets the value of the password property.
     *
     * @return
     *     possible object is
     *     {@link String }
     *
     */
    public String getPassword() {
        return password;
    }

    /**
     * Sets the value of the password property.
     *
     * @param value
     *     allowed object is
     *     {@link String }
     *
     */
    public void setPassword(String value) {
        this.password = value;
    }

    /**
     * Gets the value of the position property.
     *
     * @return
     *     possible object is
     *     {@link String }
     *
     */
    public String getPosition() {
        return position;
    }

    /**
     * Sets the value of the position property.
     *
     * @param value
     *     allowed object is
     *     {@link String }
     *
     */
    public void setPosition(String value) {
        this.position = value;
    }

    /**
     * Gets the value of the comment property.
     *
     * @return
     *     possible object is
     *     {@link String }
     *
     */
    public String getComment() {
        return comment;
    }

    /**
     * Sets the value of the comment property.
     *
     * @param value
     *     allowed object is
     *     {@link String }
     *
     */
    public void setComment(String value) {
        this.comment = value;
    }

    /**
     * Gets the value of the activeSessionHistory property.
     *
     * @return
     *     possible object is
     *     {@link ActiveSessionHistoryType }
     *
     */
    public ActiveSessionHistoryType getActiveSessionHistory() {
        return activeSessionHistory;
    }

    /**
     * Sets the value of the activeSessionHistory property.
     *
     * @param value
     *     allowed object is
     *     {@link ActiveSessionHistoryType }
     *
     */
    public void setActiveSessionHistory(ActiveSessionHistoryType value) {
        this.activeSessionHistory = value;
    }

    /**
     * Gets the value of the credentialsLocation property.
     *
     * @return
     *     possible object is
     *     {@link String }
     *
     */
    public String getCredentialsLocation() {
        return credentialsLocation;
    }

    /**
     * Sets the value of the credentialsLocation property.
     *
     * @param value
     *     allowed object is
     *     {@link String }
     *
     */
    public void setCredentialsLocation(String value) {
        this.credentialsLocation = value;
    }

}
